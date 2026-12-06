#!/usr/bin/env python3
"""End-to-end smoke test for the containerized demo application."""
import sys
import re
import urllib.error
import urllib.parse
import urllib.request
from http.cookiejar import CookieJar
from html.parser import HTMLParser


class CsrfParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.token = None

    def handle_starttag(self, tag, attrs):
        if tag.lower() != "input":
            return
        fields = dict(attrs)
        if fields.get("name") == "_csrf":
            self.token = fields.get("value")


class Client:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(CookieJar())
        )

    def request(self, path, data=None):
        headers = {"User-Agent": "Northstar-Deployment-Smoke-Test/1.0"}
        payload = None
        if data is not None:
            payload = urllib.parse.urlencode(data).encode("utf-8")
            headers["Content-Type"] = "application/x-www-form-urlencoded"
        req = urllib.request.Request(self.base + path, data=payload, headers=headers)
        try:
            with self.opener.open(req, timeout=15) as response:
                return response.status, response.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as exc:
            body = exc.read().decode("utf-8", "replace")
            raise AssertionError(f"{path} returned HTTP {exc.code}: {body[:500]}") from exc

    def get(self, path):
        status, body = self.request(path)
        assert status == 200, f"{path} returned {status}"
        return body

    def post_form(self, path, fields, page_for_token):
        page = self.get(page_for_token)
        parser = CsrfParser()
        parser.feed(page)
        assert parser.token, f"No rendered CSRF token found in {page_for_token}"
        fields = dict(fields)
        fields["_csrf"] = parser.token
        return self.request(path, fields)


def main():
    base = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:10000"
    app = Client(base)

    assert "ok" in app.get("/health").lower()
    login_page = app.get("/")
    assert "Sign in to your account" in login_page
    assert "EMAIL ADDRESS" in login_page
    app.get("/register")
    app.get("/css/bank.css")

    # Register a disposable synthetic user in the isolated SQLite container.
    status, _ = app.post_form(
        "/register",
        {
            "name": "Deployment Smoke Test",
            "email": "smoke-test@example.test",
            "password": "SmokeTest" + "-Only-2026",
            "openingDeposit": "0",
        },
        "/register",
    )
    assert status == 200

    status, dashboard = app.post_form(
        "/login",
        {"email": "smoke-test@example.test", "password": "SmokeTest" + "-Only-2026"},
        "/",
    )
    assert status == 200
    if "AVAILABLE ACCOUNT BALANCE" not in dashboard:
        dashboard = app.get("/dashboard")
    assert "AVAILABLE ACCOUNT BALANCE" in dashboard
    assert "Recent account activity" in dashboard
    assert "Download account statement" in dashboard
    assert "75.00" not in dashboard

    status, dashboard = app.post_form("/deposit", {"amount": "100.00"}, "/dashboard")
    assert status == 200
    if "100.00" not in dashboard:
        dashboard = app.get("/dashboard")
    assert "100.00" in dashboard, "Deposit did not appear on dashboard"

    status, dashboard = app.post_form("/withdraw", {"amount": "25.00"}, "/dashboard")
    assert status == 200
    dashboard = app.get("/dashboard")
    assert "75.00" in dashboard, "Expected balance after deposit/withdrawal is 75.00"

    # An overdraw must be rejected and must not change the balance.
    status, rejected_withdrawal = app.post_form("/withdraw", {"amount": "1000.00"}, "/dashboard")
    assert status == 200
    assert "Insufficient balance" in rejected_withdrawal, "Overdraw should show a validation message"
    dashboard = app.get("/dashboard")
    assert "75.00" in dashboard, "Rejected withdrawal changed the balance"

    transactions = app.get("/transactions")
    assert "Cash deposit" in transactions
    assert "Cash withdrawal" in transactions
    assert "Transaction centre" in transactions
    assert "transactionSearch" in transactions
    assert "TOTAL CREDITS" in transactions
    receipt_match = re.search(r'href="/receipt/(\d+)"', transactions)
    assert receipt_match, "Transaction history did not expose a receipt link"
    receipt = app.get("/receipt/" + receipt_match.group(1))
    assert "Withdrawal successful" in receipt
    assert "Download PDF" in receipt
    statement = app.get("/statement.csv")
    assert "Transaction ID,Date,Type,Description,Amount (INR)" in statement
    assert "WITHDRAWAL" in statement
    assert "Your cash flow" in dashboard

    # End the customer session, then verify the separate admin login and page.
    app.post_form("/logout", {}, "/dashboard")
    status, admin_page = app.post_form(
        "/login",
        {"email": "admin@example.test", "password": "SmokeAdmin" + "-Only-2026"},
        "/",
    )
    assert status == 200
    if "Administration" not in admin_page:
        admin_page = app.get("/admin")
    assert "Administration" in admin_page
    assert "Account portfolio" in admin_page
    assert "portfolio-ring" in admin_page
    assert "smoke-test@example.test" in admin_page
    assert "Transaction monitoring" in admin_page
    assert "ledgerSearch" in admin_page
    ledger_export = app.get("/admin/ledger.csv")
    assert "Date,Account,Customer,Type,Description,Amount (INR)" in ledger_export
    assert "WITHDRAWAL" in ledger_export

    print("PASS: container boot, health, login, registration, dashboard, currency rendering,")
    print("      deposit, withdrawal, cashflow chart, printable slips, CSV statements,")
    print("      and updated admin analytics, activity filters and admin ledger export.")


if __name__ == "__main__":
    main()

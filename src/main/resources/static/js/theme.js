(() => {
  const root = document.documentElement;
  const storageKey = 'northstar-theme';
  let saved = null;
  try { saved = localStorage.getItem(storageKey); } catch (_) {}
  if (!saved) saved = document.body?.classList.contains('admin-body') ? 'light' : 'dark';
  const apply = theme => {
    const value = theme === 'light' ? 'light' : 'dark';
    root.dataset.theme = value;
    const button = document.querySelector('.theme-toggle');
    if (button) {
      button.setAttribute('aria-label', value === 'dark' ? 'Switch to light theme' : 'Switch to dark theme');
      button.setAttribute('aria-pressed', String(value === 'light'));
      button.innerHTML = value === 'dark'
        ? '<span class="theme-symbol" aria-hidden="true">☼</span><span class="theme-label">Light appearance</span>'
        : '<span class="theme-symbol" aria-hidden="true">◐</span><span class="theme-label">Dark appearance</span>';
    }
  };
  apply(saved);
  const mount = () => {
    if (document.querySelector('.theme-toggle')) return;
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'theme-toggle';
    button.addEventListener('click', () => {
      const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
      apply(next);
      try { localStorage.setItem(storageKey, next); } catch (_) {}
    });
    document.body.appendChild(button);
    apply(root.dataset.theme || saved);
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', mount, { once: true });
  else mount();
})();
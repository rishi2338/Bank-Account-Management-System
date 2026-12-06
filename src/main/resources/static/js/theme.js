(() => {
  const root = document.documentElement;
  const applyDark = () => {
    root.dataset.theme = 'dark';
    try { localStorage.setItem('northstar-theme', 'dark'); } catch (_) {}
    document.querySelector('.theme-toggle')?.remove();
  };
  applyDark();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', applyDark, { once: true });
  } else {
    applyDark();
  }
})();
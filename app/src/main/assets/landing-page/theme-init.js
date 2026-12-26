// Apply saved theme immediately before first paint to prevent flash.
(function () {
  try {
    var saved = localStorage.getItem("runs_landing_theme");
    var theme = saved === "light" || saved === "dark"
      ? saved
      : (window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark");
    document.documentElement.setAttribute("data-theme", theme);
    var meta = document.getElementById("meta-theme-color");
    if (meta) meta.setAttribute("content", theme === "light" ? "#F5F7FA" : "#05070B");
  } catch (_) {}
})();

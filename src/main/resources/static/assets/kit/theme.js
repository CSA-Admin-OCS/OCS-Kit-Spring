// Light / dark mode for the admin pages. <html data-theme> is set as early as possible by the small inline script in
// templates/layouts/nav.html (and in the <head> of layouts/kit.html), so there is no flash of the other theme. This file
// connects the sun / moon switch in the navbar to it, remembers the choice, and follows the system setting until a
// choice is made. Same behaviour as the OCS-Kit-Flask backend's navbar.
(function () {
    const root = document.documentElement;
    const themeSwitch = document.getElementById("themeSwitch");
    const chosen = function () { try { return localStorage.getItem("theme"); } catch (e) { return null; } };
    const system = function () {
        return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
    };
    function apply(theme) {
        root.setAttribute("data-theme", theme);
        if (themeSwitch) themeSwitch.checked = theme === "dark";
    }
    if (themeSwitch) {
        themeSwitch.addEventListener("change", function () {
            const theme = themeSwitch.checked ? "dark" : "light";
            try { localStorage.setItem("theme", theme); } catch (e) {}
            apply(theme);
        });
    }
    apply(root.getAttribute("data-theme") || system());
    if (window.matchMedia) {
        window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", function (event) {
            if (!chosen()) apply(event.matches ? "dark" : "light");
        });
    }
    window.addEventListener("storage", function (event) {   // another tab changed it
        if (event.key === "theme" && (event.newValue === "light" || event.newValue === "dark")) apply(event.newValue);
    });

    // A click opens or closes a sub-menu of the Data menu without closing it (touch screens have no hover)
    document.querySelectorAll("[data-submenu]").forEach(function (toggle) {
        toggle.addEventListener("click", function (event) {
            event.preventDefault();
            event.stopPropagation();
            toggle.parentElement.classList.toggle("show");
        });
    });
    document.addEventListener("hide.bs.dropdown", function () {
        document.querySelectorAll(".dropdown-submenu.show").forEach(function (item) { item.classList.remove("show"); });
    });
})();

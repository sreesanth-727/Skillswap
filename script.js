// SkillSwap Global JavaScript: Theme Switcher, Auth-Aware Navbar, and Logout Handling

console.log("Welcome to SkillSwap!");

// Feature Card Interaction
const featureCards = document.querySelectorAll(".feature-card");

featureCards.forEach(function (card) {
    card.setAttribute("tabindex", "0");
    card.setAttribute("role", "link");
    card.addEventListener("click", function () {
        window.location.href = "findskill.html";
    });
    card.addEventListener("keydown", function (event) {
        if (event.key === "Enter" || event.key === " ") {
            event.preventDefault();
            window.location.href = "findskill.html";
        }
    });
});

// SKILLSWAP THEME SWITCHER
const themeToggle = document.getElementById("themeToggle");
const savedTheme = localStorage.getItem("skillswap-theme") || "light";

document.documentElement.setAttribute("data-theme", savedTheme);

function updateThemeButton() {
    if (themeToggle) {
        const currentTheme = document.documentElement.getAttribute("data-theme");
        themeToggle.textContent = currentTheme === "dark" ? "☀️" : "🌙";
    }
}

updateThemeButton();

if (themeToggle) {
    themeToggle.addEventListener("click", () => {
        const currentTheme = document.documentElement.getAttribute("data-theme");
        const newTheme = currentTheme === "dark" ? "light" : "dark";

        document.documentElement.setAttribute("data-theme", newTheme);
        localStorage.setItem("skillswap-theme", newTheme);
        updateThemeButton();
    });
}

// AUTH-AWARE NAVBAR & LOGOUT HANDLERS
function bindLogoutHandlers() {
    const api = window.SkillSwapApi;
    if (!api) {
        return;
    }

    const logoutSelectors = [
        "[data-logout]",
        ".logout-btn",
        ".profile-logout",
        'header .navbar a.signup-btn[href="index.html"]'
    ];

    document.querySelectorAll(logoutSelectors.join(", ")).forEach((element) => {
        if (element.dataset.logoutBound === "true") {
            return;
        }
        element.dataset.logoutBound = "true";
        element.addEventListener("click", (event) => {
            event.preventDefault();
            api.logout("index.html");
        });
    });
}

function syncAuthNavbar() {
    const api = window.SkillSwapApi;
    if (!api) {
        return;
    }

    const navButtons = document.querySelector(".navbar .nav-buttons");
    if (navButtons) {
        const hasLoginLink = navButtons.querySelector('a[href="login.html"]');
        const hasRegisterLink = navButtons.querySelector('a[href="register.html"]');

        if (hasLoginLink && hasRegisterLink && api.isAuthenticated()) {
            navButtons.innerHTML =
                '<a href="dashboard.html" class="login-btn">Dashboard</a>' +
                '<a href="index.html" class="signup-btn" data-logout="true">Logout</a>';
        }
    }

    bindLogoutHandlers();
}

if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", syncAuthNavbar);
} else {
    syncAuthNavbar();
}

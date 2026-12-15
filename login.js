(function () {
    "use strict";

    const api = window.SkillSwapApi;
    const loginForm = document.getElementById("loginForm");
    const emailInput = document.getElementById("email");
    const passwordInput = document.getElementById("password");
    const feedbackEl = document.getElementById("loginFeedback");
    const submitBtn = loginForm ? loginForm.querySelector('button[type="submit"]') : null;

    let isSubmitting = false;

    function displayFeedback(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    async function initLoginPage() {
        if (!api) {
            return;
        }

        const params = new URLSearchParams(window.location.search);
        const reason = params.get("reason");
        if (reason === "expired") {
            displayFeedback("Your session has expired. Please log in again.", "info");
        } else if (reason === "auth_required") {
            displayFeedback("Please log in to access your SkillSwap workspace.", "info");
        }

        if (api.isAuthenticated()) {
            try {
                const user = await api.verifySession();
                if (user) {
                    window.location.href = "dashboard.html";
                }
            } catch (_err) {
                // Keep user on login page if backend is temporarily unreachable.
            }
        }
    }

    if (loginForm && api) {
        loginForm.addEventListener("submit", async function (event) {
            event.preventDefault();
            if (isSubmitting) {
                return;
            }

            api.clearFeedback(feedbackEl);

            const email = (emailInput ? emailInput.value : "").trim();
            const password = passwordInput ? passwordInput.value : "";

            if (!email || !password) {
                displayFeedback("Please enter both your email address and password.", "error");
                return;
            }

            isSubmitting = true;
            api.setButtonLoading(submitBtn, true, "Logging in...");

            let redirecting = false;
            try {
                const authResponse = await api.post(
                    "/api/auth/login",
                    { email, password },
                    { auth: false, redirectOnUnauthorized: false }
                );

                api.setSession(authResponse);
                displayFeedback("Login successful! Redirecting to your dashboard...", "success");
                redirecting = true;
                window.location.href = "dashboard.html";
            } catch (err) {
                displayFeedback(api.formatErrorMessage(err), "error");
            } finally {
                if (!redirecting) {
                    isSubmitting = false;
                    api.setButtonLoading(submitBtn, false);
                }
            }
        });
    }

    initLoginPage();
})();

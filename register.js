(function () {
    "use strict";

    const api = window.SkillSwapApi;
    const registerForm = document.getElementById("registerForm");
    const nameInput = document.getElementById("name");
    const emailInput = document.getElementById("email");
    const passwordInput = document.getElementById("password");
    const confirmPasswordInput = document.getElementById("confirmPassword");
    const feedbackEl = document.getElementById("registerFeedback");
    const submitBtn = registerForm ? registerForm.querySelector('button[type="submit"]') : null;

    let isSubmitting = false;

    function displayFeedback(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    async function initRegisterPage() {
        if (!api) {
            return;
        }
        if (api.isAuthenticated()) {
            try {
                const user = await api.verifySession();
                if (user) {
                    window.location.href = "dashboard.html";
                }
            } catch (_err) {
                // Allow registration page to remain usable if offline.
            }
        }
    }

    if (registerForm && api) {
        registerForm.addEventListener("submit", async function (event) {
            event.preventDefault();
            if (isSubmitting) {
                return;
            }

            api.clearFeedback(feedbackEl);

            const fullName = (nameInput ? nameInput.value : "").trim();
            const email = (emailInput ? emailInput.value : "").trim();
            const password = passwordInput ? passwordInput.value : "";
            const confirmPassword = confirmPasswordInput ? confirmPasswordInput.value : "";

            if (fullName.length < 2) {
                displayFeedback("Full name must be at least 2 characters.", "error");
                return;
            }
            if (!email) {
                displayFeedback("Please provide a valid email address.", "error");
                return;
            }
            if (password.length < 6) {
                displayFeedback("Password must contain at least 6 characters!", "error");
                return;
            }
            if (password !== confirmPassword) {
                displayFeedback("Passwords do not match!", "error");
                return;
            }

            isSubmitting = true;
            api.setButtonLoading(submitBtn, true, "Creating Account...");

            let redirecting = false;
            try {
                const authResponse = await api.post(
                    "/api/auth/register",
                    { fullName, email, password },
                    { auth: false, redirectOnUnauthorized: false }
                );

                api.setSession(authResponse);
                displayFeedback("Account created! Redirecting to your dashboard...", "success");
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

    initRegisterPage();
})();

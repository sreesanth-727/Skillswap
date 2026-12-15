// Centralized SkillSwap API client, auth session manager, and UI helpers.
// Uses Bearer JWT in localStorage for local development; isolated behind this module
// so migrating to HttpOnly cookie authentication later requires changes only here.

(function (global) {
    "use strict";

    const DEFAULT_BACKEND_ORIGIN = "http://localhost:8081";
    const TOKEN_KEY = "skillswap-token";
    const USER_KEY = "skillswap-user";

    function resolveApiBaseUrl() {
        if (typeof global.SKILLSWAP_API_BASE === "string") {
            return global.SKILLSWAP_API_BASE.replace(/\/+$/, "");
        }
        const loc = global.location;
        if (loc && loc.protocol.startsWith("http") && loc.port === "8081") {
            return "";
        }
        return DEFAULT_BACKEND_ORIGIN;
    }

    const API_BASE_URL = resolveApiBaseUrl();

    class ApiClientError extends Error {
        constructor(message, status, validationErrors = null, path = null) {
            super(message);
            this.name = "ApiClientError";
            this.status = status;
            this.validationErrors = validationErrors;
            this.path = path;
        }
    }

    function sanitizeUserSummary(user) {
        if (!user || typeof user !== "object") {
            return null;
        }
        return {
            id: user.id ?? null,
            fullName: user.fullName || "",
            email: user.email || "",
            bio: user.bio || null,
            avatarEmoji: user.avatarEmoji || "👨‍💻",
            createdAt: user.createdAt || null
        };
    }

    function getToken() {
        try {
            return global.localStorage.getItem(TOKEN_KEY);
        } catch (_err) {
            return null;
        }
    }

    function getCurrentUser() {
        try {
            const raw = global.localStorage.getItem(USER_KEY);
            return raw ? JSON.parse(raw) : null;
        } catch (_err) {
            return null;
        }
    }

    function setSession(authResponse) {
        if (!authResponse || !authResponse.token) {
            return;
        }
        try {
            global.localStorage.setItem(TOKEN_KEY, authResponse.token);
            const safeUser = sanitizeUserSummary(authResponse.user);
            if (safeUser) {
                global.localStorage.setItem(USER_KEY, JSON.stringify(safeUser));
            }
        } catch (_err) {
            // Ignore storage quota/privacy-mode errors gracefully.
        }
    }

    function updateStoredUser(user) {
        const safeUser = sanitizeUserSummary(user);
        if (!safeUser) {
            return;
        }
        try {
            global.localStorage.setItem(USER_KEY, JSON.stringify(safeUser));
        } catch (_err) {
            // Ignore storage errors gracefully.
        }
    }

    function clearSession() {
        try {
            global.localStorage.removeItem(TOKEN_KEY);
            global.localStorage.removeItem(USER_KEY);
        } catch (_err) {
            // Ignore storage errors gracefully.
        }
    }

    function isAuthenticated() {
        return Boolean(getToken());
    }

    function isAuthPage() {
        const pathname = (global.location && global.location.pathname) || "";
        return /\/(login|register)\.html$/i.test(pathname);
    }

    function redirectToLogin(reason) {
        clearSession();
        if (!isAuthPage()) {
            const suffix = reason ? "?reason=" + encodeURIComponent(reason) : "";
            global.location.href = "login.html" + suffix;
        }
    }

    function requireAuth() {
        if (!isAuthenticated()) {
            redirectToLogin("auth_required");
            return false;
        }
        return true;
    }

    function logout(redirectTarget = "index.html") {
        clearSession();
        global.location.href = redirectTarget;
    }

    function buildQueryString(params) {
        if (!params || typeof params !== "object") {
            return "";
        }
        const search = new URLSearchParams();
        Object.entries(params).forEach(([key, value]) => {
            if (value !== undefined && value !== null && String(value).trim() !== "") {
                search.set(key, String(value).trim());
            }
        });
        const encoded = search.toString();
        return encoded ? "?" + encoded : "";
    }

    async function parseResponseBody(response) {
        if (response.status === 204) {
            return null;
        }
        const text = await response.text();
        if (!text) {
            return null;
        }
        const contentType = response.headers.get("content-type") || "";
        if (contentType.includes("application/json") || text.startsWith("{") || text.startsWith("[")) {
            try {
                return JSON.parse(text);
            } catch (_err) {
                return null;
            }
        }
        return text;
    }

    async function apiRequest(path, options = {}) {
        const {
            method = "GET",
            body,
            headers = {},
            auth = true,
            redirectOnUnauthorized = true,
            credentials = "include"
        } = options;

        const requestHeaders = {
            Accept: "application/json",
            ...headers
        };

        let requestBody = body;
        if (body !== undefined && body !== null && typeof body === "object" && !(body instanceof FormData)) {
            if (!requestHeaders["Content-Type"]) {
                requestHeaders["Content-Type"] = "application/json";
            }
            requestBody = JSON.stringify(body);
        }

        if (auth) {
            const token = getToken();
            if (token) {
                requestHeaders.Authorization = "Bearer " + token;
            }
        }

        let response;
        try {
            response = await global.fetch(API_BASE_URL + path, {
                method,
                headers: requestHeaders,
                body: requestBody,
                credentials
            });
        } catch (_networkErr) {
            throw new ApiClientError(
                "Unable to connect to the SkillSwap server on port 8081. Please ensure the backend is running.",
                0
            );
        }

        const payload = await parseResponseBody(response);

        if (!response.ok) {
            if (response.status === 401 && auth && redirectOnUnauthorized) {
                redirectToLogin("expired");
            }
            const message =
                (payload && typeof payload === "object" && payload.message) ||
                response.statusText ||
                "Request failed (" + response.status + ")";
            const validationErrors =
                payload && typeof payload === "object" ? payload.validationErrors || null : null;
            const errorPath =
                payload && typeof payload === "object" ? payload.path || path : path;

            throw new ApiClientError(message, response.status, validationErrors, errorPath);
        }

        return payload;
    }

    async function verifySession() {
        if (!isAuthenticated()) {
            return null;
        }
        try {
            const user = await apiRequest("/api/auth/me", { redirectOnUnauthorized: false });
            updateStoredUser(user);
            return user;
        } catch (err) {
            if (err instanceof ApiClientError && err.status === 401) {
                clearSession();
                return null;
            }
            throw err;
        }
    }

    function escapeHtml(value) {
        if (value === null || value === undefined) {
            return "";
        }
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function formatErrorMessage(err) {
        if (!err) {
            return "An unexpected error occurred.";
        }
        if (err instanceof ApiClientError && err.validationErrors) {
            const details = Object.values(err.validationErrors).filter(Boolean);
            if (details.length > 0) {
                return details.join(" ");
            }
        }
        return err.message || "An unexpected error occurred.";
    }

    function showFeedback(element, message, type = "error", validationErrors = null) {
        if (!element) {
            return;
        }
        let fullMessage = message || "";
        if (validationErrors && typeof validationErrors === "object") {
            const details = Object.values(validationErrors).filter(Boolean);
            if (details.length > 0) {
                fullMessage = details.join(" • ");
            }
        }
        element.textContent = fullMessage;
        element.className = "api-feedback is-" + type;
        element.style.display = fullMessage ? "block" : "none";
    }

    function clearFeedback(element) {
        if (!element) {
            return;
        }
        element.textContent = "";
        element.className = "api-feedback";
        element.style.display = "none";
    }

    function setButtonLoading(button, isLoading, loadingText = "Loading...") {
        if (!button) {
            return;
        }
        if (isLoading) {
            if (!button.dataset.originalText) {
                button.dataset.originalText = button.textContent;
            }
            button.disabled = true;
            button.textContent = loadingText;
        } else {
            button.disabled = false;
            if (button.dataset.originalText) {
                button.textContent = button.dataset.originalText;
            }
        }
    }

    function formatStatCount(count) {
        const numeric = Number(count) || 0;
        return numeric >= 0 && numeric < 10 ? "0" + numeric : String(numeric);
    }

    global.SkillSwapApi = {
        API_BASE_URL,
        ApiClientError,
        getToken,
        getCurrentUser,
        setSession,
        updateStoredUser,
        clearSession,
        isAuthenticated,
        requireAuth,
        verifySession,
        logout,
        buildQueryString,
        request: apiRequest,
        get: (path, options = {}) => apiRequest(path, { ...options, method: "GET" }),
        post: (path, body, options = {}) => apiRequest(path, { ...options, method: "POST", body }),
        put: (path, body, options = {}) => apiRequest(path, { ...options, method: "PUT", body }),
        patch: (path, body, options = {}) => apiRequest(path, { ...options, method: "PATCH", body }),
        del: (path, options = {}) => apiRequest(path, { ...options, method: "DELETE" }),
        escapeHtml,
        formatErrorMessage,
        showFeedback,
        clearFeedback,
        setButtonLoading,
        formatStatCount
    };
})(window);

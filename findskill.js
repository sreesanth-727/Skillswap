(function () {
    "use strict";

    const api = window.SkillSwapApi;
    if (!api || !api.requireAuth()) {
        return;
    }

    const PAGE_SIZE = 12;

    const feedbackEl = document.getElementById("discoverFeedback");
    const searchInput = document.getElementById("searchInput");
    const categoryFilter = document.getElementById("categoryFilter");
    const skillTypeFilter = document.getElementById("skillTypeFilter");
    const proficiencyFilter = document.getElementById("proficiencyFilter");
    const searchBtn = document.getElementById("searchBtn");

    const usersContainer = document.getElementById("usersContainer");
    const noResultsEl = document.getElementById("noResults");
    const paginationBar = document.getElementById("discoverPagination");
    const prevPageBtn = document.getElementById("prevPageBtn");
    const nextPageBtn = document.getElementById("nextPageBtn");
    const paginationInfo = document.getElementById("paginationInfo");
    const connectionsGrid = document.getElementById("connectionsGrid");

    let currentPage = 0;
    let searchDebounceTimer = null;
    const inFlightConnections = new Set();

    function showBanner(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    function renderSkillPills(skills, emptyLabel) {
        if (!Array.isArray(skills) || skills.length === 0) {
            return '<span style="font-size: 12px; color: var(--muted);">' + api.escapeHtml(emptyLabel) + "</span>";
        }
        return skills
            .map((s) => {
                const name = api.escapeHtml(s.name);
                const level = s.proficiency ? " · " + api.escapeHtml(s.proficiency.toLowerCase()) : "";
                return '<span class="card-skill-pill">' + name + level + "</span>";
            })
            .join("");
    }

    function buildConnectButtonHtml(user) {
        const userId = Number(user.userId);
        const name = api.escapeHtml(user.fullName);
        const status = user.connectionStatus || "NONE";

        if (status === "ACCEPTED") {
            return '<button type="button" class="connect-btn" disabled>Connected ✓</button>';
        }
        if (status === "PENDING_SENT") {
            return '<button type="button" class="connect-btn" disabled>Request Sent</button>';
        }
        if (status === "PENDING_RECEIVED") {
            return '<button type="button" class="connect-btn" data-action="scroll-requests">Respond Below ↓</button>';
        }
        const label = status === "REJECTED" ? "Connect Again" : "Connect";
        return (
            '<button type="button" class="connect-btn" data-action="connect" data-user-id="' +
            userId +
            '" data-user-name="' +
            name +
            '">' +
            label +
            "</button>"
        );
    }

    function renderDiscoverPage(data) {
        const users = (data && data.content) || [];
        const totalElements = Number(data && data.totalElements) || 0;
        const totalPages = Number(data && data.totalPages) || 0;
        const page = Number(data && data.page) || 0;

        if (users.length === 0) {
            usersContainer.innerHTML = "";
            if (noResultsEl) {
                noResultsEl.style.display = "block";
            }
            if (paginationBar) {
                paginationBar.style.display = "none";
            }
            return;
        }

        if (noResultsEl) {
            noResultsEl.style.display = "none";
        }

        usersContainer.innerHTML = users
            .map((user) => {
                const avatar = api.escapeHtml(user.avatarEmoji || "👨‍💻");
                const fullName = api.escapeHtml(user.fullName || "SkillSwap Member");
                const bio = api.escapeHtml(user.bio || "Ready to share skills and learn together.");

                return (
                    '<article class="user-card" data-user-id="' + Number(user.userId) + '">' +
                    '  <div class="user-card-header">' +
                    '    <div class="user-avatar">' + avatar + "</div>" +
                    "    <div>" +
                    "      <h2>" + fullName + "</h2>" +
                    "    </div>" +
                    "  </div>" +
                    '  <p class="user-card-bio">' + bio + "</p>" +
                    '  <div class="card-skill-group">' +
                    '    <span class="card-skill-label">Can Teach</span>' +
                    '    <div class="card-skill-pills">' + renderSkillPills(user.teachSkills, "None listed") + "</div>" +
                    "  </div>" +
                    '  <div class="card-skill-group">' +
                    '    <span class="card-skill-label">Wants to Learn</span>' +
                    '    <div class="card-skill-pills">' + renderSkillPills(user.learnSkills, "None listed") + "</div>" +
                    "  </div>" +
                    "  " + buildConnectButtonHtml(user) +
                    "</article>"
                );
            })
            .join("");

        if (paginationBar) {
            paginationBar.style.display = totalPages > 1 || totalElements > PAGE_SIZE ? "flex" : "none";
            if (paginationInfo) {
                paginationInfo.textContent =
                    "Page " + (page + 1) + " of " + Math.max(totalPages, 1) + " (" + totalElements + " users)";
            }
            if (prevPageBtn) {
                prevPageBtn.disabled = page <= 0;
            }
            if (nextPageBtn) {
                nextPageBtn.disabled = !(data && data.hasNext);
            }
        }
    }

    async function loadDiscover(pageIndex = 0) {
        currentPage = pageIndex;
        if (usersContainer) {
            usersContainer.innerHTML = '<div class="user-card"><p>Searching SkillSwap members...</p></div>';
        }
        if (noResultsEl) {
            noResultsEl.style.display = "none";
        }

        const qs = api.buildQueryString({
            q: searchInput ? searchInput.value : "",
            category: categoryFilter ? categoryFilter.value : "all",
            skillType: skillTypeFilter ? skillTypeFilter.value : "",
            proficiency: proficiencyFilter ? proficiencyFilter.value : "",
            page: currentPage,
            size: PAGE_SIZE
        });

        try {
            const pageData = await api.get("/api/discover" + qs);
            renderDiscoverPage(pageData);
        } catch (err) {
            usersContainer.innerHTML = "";
            showBanner(api.formatErrorMessage(err), "error");
        }
    }

    function renderConnectionColumn(title, items, emptyText, renderItemFn) {
        const body =
            !Array.isArray(items) || items.length === 0
                ? '<p style="color: var(--muted); font-size: 13px;">' + api.escapeHtml(emptyText) + "</p>"
                : items.map(renderItemFn).join("");

        return (
            '<div class="connection-panel">' +
            "  <h3>" + api.escapeHtml(title) + " (" + (items ? items.length : 0) + ")</h3>" +
            body +
            "</div>"
        );
    }

    function renderConnections(overview) {
        if (!connectionsGrid) {
            return;
        }
        const incoming = (overview && overview.incoming) || [];
        const outgoing = (overview && overview.outgoing) || [];
        const accepted = (overview && overview.accepted) || [];

        const incomingHtml = renderConnectionColumn(
            "Incoming Requests",
            incoming,
            "No pending incoming requests.",
            (conn) => {
                const req = conn.requester || {};
                const name = api.escapeHtml(req.fullName || "User");
                const avatar = api.escapeHtml(req.avatarEmoji || "👤");
                const msg = conn.message ? '"' + api.escapeHtml(conn.message) + '"' : "Wants to swap skills with you.";
                return (
                    '<div class="connection-item">' +
                    '  <div class="connection-item-title">' + avatar + " " + name + "</div>" +
                    '  <div class="connection-item-meta">' + msg + "</div>" +
                    '  <div class="connection-actions">' +
                    '    <button type="button" class="conn-accept-btn" data-conn-action="ACCEPTED" data-conn-id="' + Number(conn.id) + '">Accept</button>' +
                    '    <button type="button" class="conn-reject-btn" data-conn-action="REJECTED" data-conn-id="' + Number(conn.id) + '">Decline</button>' +
                    "  </div>" +
                    "</div>"
                );
            }
        );

        const outgoingHtml = renderConnectionColumn(
            "Sent Requests",
            outgoing,
            "No pending sent requests.",
            (conn) => {
                const rec = conn.recipient || {};
                const name = api.escapeHtml(rec.fullName || "User");
                const avatar = api.escapeHtml(rec.avatarEmoji || "👤");
                return (
                    '<div class="connection-item">' +
                    '  <div class="connection-item-title">' + avatar + " " + name + "</div>" +
                    '  <div class="connection-item-meta">Status: Pending response</div>' +
                    "</div>"
                );
            }
        );

        const acceptedHtml = renderConnectionColumn(
            "Connected Partners",
            accepted,
            "No active connections yet.",
            (conn) => {
                const peer = conn.direction === "OUTGOING" ? conn.recipient : conn.requester;
                const name = api.escapeHtml((peer && peer.fullName) || "Partner");
                const avatar = api.escapeHtml((peer && peer.avatarEmoji) || "🤝");
                const bio = api.escapeHtml((peer && peer.bio) || "Connected for skill exchange.");
                return (
                    '<div class="connection-item">' +
                    '  <div class="connection-item-title">' + avatar + " " + name + "</div>" +
                    '  <div class="connection-item-meta">' + bio + "</div>" +
                    "</div>"
                );
            }
        );

        connectionsGrid.innerHTML = incomingHtml + outgoingHtml + acceptedHtml;
    }

    async function loadConnections() {
        try {
            const overview = await api.get("/api/connections");
            renderConnections(overview);
        } catch (err) {
            if (connectionsGrid) {
                connectionsGrid.innerHTML =
                    '<div class="connection-panel"><p style="color:#b42318;">' +
                    api.escapeHtml(api.formatErrorMessage(err)) +
                    "</p></div>";
            }
        }
    }

    async function handleConnectClick(button) {
        const userId = Number(button.dataset.userId);
        const userName = button.dataset.userName || "this member";
        if (!userId || inFlightConnections.has(userId)) {
            return;
        }

        inFlightConnections.add(userId);
        api.setButtonLoading(button, true, "Sending...");
        api.clearFeedback(feedbackEl);

        try {
            await api.post("/api/connections", {
                recipientId: userId,
                message: "Hi " + userName + ", I'd love to exchange skills on SkillSwap!"
            });
            button.textContent = "Request Sent";
            button.disabled = true;
            showBanner("Connection request sent to " + userName + "!", "success");
            await loadConnections();
        } catch (err) {
            api.setButtonLoading(button, false);
            showBanner(api.formatErrorMessage(err), "error");
        } finally {
            inFlightConnections.delete(userId);
        }
    }

    async function handleConnectionDecision(button) {
        const connId = Number(button.dataset.connId);
        const status = button.dataset.connAction;
        if (!connId || !status) {
            return;
        }
        button.disabled = true;
        api.clearFeedback(feedbackEl);

        try {
            await api.patch("/api/connections/" + encodeURIComponent(connId), { status });
            showBanner(
                status === "ACCEPTED" ? "Connection request accepted!" : "Connection request declined.",
                "success"
            );
            await Promise.all([loadConnections(), loadDiscover(currentPage)]);
        } catch (err) {
            button.disabled = false;
            showBanner(api.formatErrorMessage(err), "error");
        }
    }

    if (usersContainer) {
        usersContainer.addEventListener("click", (event) => {
            const connectBtn = event.target.closest('button[data-action="connect"]');
            if (connectBtn) {
                handleConnectClick(connectBtn);
                return;
            }
            const scrollBtn = event.target.closest('button[data-action="scroll-requests"]');
            if (scrollBtn && connectionsGrid) {
                connectionsGrid.scrollIntoView({ behavior: "smooth" });
            }
        });
    }

    if (connectionsGrid) {
        connectionsGrid.addEventListener("click", (event) => {
            const btn = event.target.closest("button[data-conn-action]");
            if (btn) {
                handleConnectionDecision(btn);
            }
        });
    }

    if (searchBtn) {
        searchBtn.addEventListener("click", () => loadDiscover(0));
    }
    if (searchInput) {
        searchInput.addEventListener("input", () => {
            clearTimeout(searchDebounceTimer);
            searchDebounceTimer = setTimeout(() => loadDiscover(0), 280);
        });
        searchInput.addEventListener("keydown", (event) => {
            if (event.key === "Enter") {
                event.preventDefault();
                loadDiscover(0);
            }
        });
    }
    [categoryFilter, skillTypeFilter, proficiencyFilter].forEach((el) => {
        if (el) {
            el.addEventListener("change", () => loadDiscover(0));
        }
    });

    if (prevPageBtn) {
        prevPageBtn.addEventListener("click", () => {
            if (currentPage > 0) {
                loadDiscover(currentPage - 1);
            }
        });
    }
    if (nextPageBtn) {
        nextPageBtn.addEventListener("click", () => loadDiscover(currentPage + 1));
    }

    Promise.all([loadDiscover(0), loadConnections()]);
})();

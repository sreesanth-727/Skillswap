(function () {
    "use strict";

    const api = window.SkillSwapApi;
    if (!api || !api.requireAuth()) {
        return;
    }

    const PAGE_SIZE = 12;

    const feedbackEl = document.getElementById("matchFeedback");
    const myTeachTextEl = document.getElementById("myTeachSkillsText");
    const myLearnTextEl = document.getElementById("myLearnSkillsText");
    const searchInput = document.getElementById("matchSearchInput");
    const matchTypeFilter = document.getElementById("matchTypeFilter");
    const categoryFilter = document.getElementById("matchCategoryFilter");
    const minScoreFilter = document.getElementById("matchMinScoreFilter");
    const refreshBtn = document.getElementById("refreshMatchesBtn");
    const providerTagEl = document.getElementById("matchProviderTag");

    const matchResultsEl = document.getElementById("matchResults");
    const noMatchesEl = document.getElementById("noMatches");
    const paginationBar = document.getElementById("matchPagination");
    const prevBtn = document.getElementById("matchPrevBtn");
    const nextBtn = document.getElementById("matchNextBtn");
    const pageInfoEl = document.getElementById("matchPageInfo");
    const connectionsGridEl = document.getElementById("matchConnectionsGrid");

    let currentPage = 0;
    let isRefreshing = false;
    let searchDebounceTimer = null;
    const inFlightConnects = new Set();

    function showBanner(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    function buildMatchQuery(pageIndex) {
        return api.buildQueryString({
            q: searchInput ? searchInput.value : "",
            matchType: matchTypeFilter ? matchTypeFilter.value : "",
            category: categoryFilter ? categoryFilter.value : "all",
            minScore: minScoreFilter ? minScoreFilter.value : "0",
            page: pageIndex,
            size: PAGE_SIZE
        });
    }

    function formatSkillList(skills) {
        if (!Array.isArray(skills) || skills.length === 0) {
            return "None yet";
        }
        return skills.map((s) => (typeof s === "string" ? s : s.name)).join(", ");
    }

    async function loadMySkillsSummary() {
        try {
            const profile = await api.get("/api/profile/me");
            if (myTeachTextEl) {
                myTeachTextEl.textContent = formatSkillList(profile && profile.teachSkills);
            }
            if (myLearnTextEl) {
                myLearnTextEl.textContent = formatSkillList(profile && profile.learnSkills);
            }
        } catch (_err) {
            if (myTeachTextEl) {
                myTeachTextEl.textContent = "Unable to load skills";
            }
            if (myLearnTextEl) {
                myLearnTextEl.textContent = "Unable to load learning goals";
            }
        }
    }

    function renderMatchesPage(data) {
        if (providerTagEl && data && data.provider) {
            providerTagEl.textContent = "(AI Engine: " + data.provider + ")";
        }

        const matches = (data && data.content) || [];
        const totalElements = Number(data && data.totalElements) || 0;
        const totalPages = Number(data && data.totalPages) || 0;
        const page = Number(data && data.page) || 0;

        if (matches.length === 0) {
            matchResultsEl.innerHTML = "";
            if (noMatchesEl) {
                noMatchesEl.style.display = "block";
            }
            if (paginationBar) {
                paginationBar.style.display = "none";
            }
            return;
        }

        if (noMatchesEl) {
            noMatchesEl.style.display = "none";
        }

        matchResultsEl.innerHTML = matches
            .map((match) => {
                const userId = Number(match.userId);
                const avatar = api.escapeHtml(match.avatarEmoji || "👨‍💻");
                const fullName = api.escapeHtml(match.fullName || "SkillSwap Member");
                const bio = api.escapeHtml(match.bio || "Ready to collaborate and swap skills.");
                const score = Number(match.matchScore) || 0;
                const isTwoWay = match.matchType === "TWO_WAY";
                const statusBadgeClass = isTwoWay ? "match-status" : "match-status one-way";
                const statusBadgeLabel = isTwoWay ? "Two-Way Match ✓" : "One-Way Match";
                const explanation = api.escapeHtml(match.explanation || "");

                const teachYou = formatSkillList(match.matchedSkillsYouLearn);
                const learnFromYou = formatSkillList(match.matchedSkillsYouTeach);
                const allTeach = formatSkillList(match.teachSkills);
                const allLearn = formatSkillList(match.learnSkills);

                return (
                    '<div class="match-card" data-user-id="' + userId + '">' +
                    '  <div class="match-card-top">' +
                    '    <div class="match-avatar">' + avatar + "</div>" +
                    '    <span class="match-score-badge">' + score + "% Match</span>" +
                    "  </div>" +
                    "  <h3>" + fullName + "</h3>" +
                    '  <p class="match-bio">' + bio + "</p>" +
                    '  <span class="' + statusBadgeClass + '">' + statusBadgeLabel + "</span>" +
                    '  <div class="match-reason">' + explanation + "</div>" +
                    '  <p><strong>Can Teach You:</strong> ' + api.escapeHtml(teachYou) + "</p>" +
                    '  <p><strong>Wants From You:</strong> ' + api.escapeHtml(learnFromYou) + "</p>" +
                    '  <p style="font-size: 12px; color: var(--muted);">All Teach: ' + api.escapeHtml(allTeach) + " · Learn: " + api.escapeHtml(allLearn) + "</p>" +
                    '  <button type="button" class="connect-btn" data-action="connect" data-user-id="' + userId + '" data-user-name="' + fullName + '">Connect</button>' +
                    "</div>"
                );
            })
            .join("");

        if (paginationBar) {
            paginationBar.style.display = totalPages > 1 || totalElements > PAGE_SIZE ? "flex" : "none";
            if (pageInfoEl) {
                pageInfoEl.textContent =
                    "Page " + (page + 1) + " of " + Math.max(totalPages, 1) + " (" + totalElements + " matches)";
            }
            if (prevBtn) {
                prevBtn.disabled = page <= 0;
            }
            if (nextBtn) {
                nextBtn.disabled = !(data && data.hasNext);
            }
        }
    }

    async function loadMatches(pageIndex = 0) {
        currentPage = pageIndex;
        if (matchResultsEl) {
            matchResultsEl.innerHTML = '<div class="match-card"><p>Finding your best skill matches...</p></div>';
        }
        if (noMatchesEl) {
            noMatchesEl.style.display = "none";
        }

        try {
            const pageData = await api.get("/api/matches" + buildMatchQuery(currentPage));
            renderMatchesPage(pageData);
        } catch (err) {
            matchResultsEl.innerHTML = "";
            showBanner(api.formatErrorMessage(err), "error");
        }
    }

    async function refreshMatches() {
        if (isRefreshing) {
            return;
        }
        isRefreshing = true;
        api.setButtonLoading(refreshBtn, true, "Refreshing...");
        api.clearFeedback(feedbackEl);

        try {
            const refreshed = await api.post("/api/matches/refresh" + buildMatchQuery(0), null);
            currentPage = 0;
            renderMatchesPage(refreshed);
            showBanner("AI match recommendations refreshed!", "success");
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
        } finally {
            isRefreshing = false;
            api.setButtonLoading(refreshBtn, false);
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
        if (!connectionsGridEl) {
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

        connectionsGridEl.innerHTML = incomingHtml + outgoingHtml + acceptedHtml;
    }

    async function loadConnections() {
        try {
            const overview = await api.get("/api/connections");
            renderConnections(overview);
        } catch (err) {
            if (connectionsGridEl) {
                connectionsGridEl.innerHTML =
                    '<div class="connection-panel"><p style="color:#b42318;">' +
                    api.escapeHtml(api.formatErrorMessage(err)) +
                    "</p></div>";
            }
        }
    }

    async function handleConnectClick(button) {
        const userId = Number(button.dataset.userId);
        const userName = button.dataset.userName || "this partner";
        if (!userId || inFlightConnects.has(userId)) {
            return;
        }

        inFlightConnects.add(userId);
        api.setButtonLoading(button, true, "Sending...");
        api.clearFeedback(feedbackEl);

        try {
            await api.post("/api/connections", {
                recipientId: userId,
                message: "Hi " + userName + ", our SkillSwap skills are a great match!"
            });
            button.textContent = "Request Sent";
            button.disabled = true;
            showBanner("Connection request sent to " + userName + "!", "success");
            await Promise.all([loadConnections(), loadMatches(currentPage)]);
        } catch (err) {
            api.setButtonLoading(button, false);
            showBanner(api.formatErrorMessage(err), "error");
        } finally {
            inFlightConnects.delete(userId);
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
            await Promise.all([loadConnections(), loadMatches(currentPage)]);
        } catch (err) {
            button.disabled = false;
            showBanner(api.formatErrorMessage(err), "error");
        }
    }

    if (matchResultsEl) {
        matchResultsEl.addEventListener("click", (event) => {
            const btn = event.target.closest('button[data-action="connect"]');
            if (btn) {
                handleConnectClick(btn);
            }
        });
    }

    if (connectionsGridEl) {
        connectionsGridEl.addEventListener("click", (event) => {
            const btn = event.target.closest("button[data-conn-action]");
            if (btn) {
                handleConnectionDecision(btn);
            }
        });
    }

    if (refreshBtn) {
        refreshBtn.addEventListener("click", refreshMatches);
    }

    if (searchInput) {
        searchInput.addEventListener("input", () => {
            clearTimeout(searchDebounceTimer);
            searchDebounceTimer = setTimeout(() => loadMatches(0), 280);
        });
    }

    [matchTypeFilter, categoryFilter, minScoreFilter].forEach((el) => {
        if (el) {
            el.addEventListener("change", () => loadMatches(0));
        }
    });

    if (prevBtn) {
        prevBtn.addEventListener("click", () => {
            if (currentPage > 0) {
                loadMatches(currentPage - 1);
            }
        });
    }
    if (nextBtn) {
        nextBtn.addEventListener("click", () => loadMatches(currentPage + 1));
    }

    Promise.all([loadMySkillsSummary(), loadMatches(0), loadConnections()]);
})();

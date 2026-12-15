(function () {
    "use strict";

    const api = window.SkillSwapApi;
    if (!api || !api.requireAuth()) {
        return;
    }

    const feedbackEl = document.getElementById("dashboardFeedback");
    const welcomeHeadingEl = document.getElementById("welcomeHeading");
    const welcomeAvatarEl = document.getElementById("welcomeAvatar");
    const teachCountEl = document.getElementById("statTeachCount");
    const learnCountEl = document.getElementById("statLearnCount");
    const connectionCountEl = document.getElementById("statConnectionCount");
    const connectionNoteEl = document.getElementById("statConnectionNote");
    const teachSkillsEl = document.getElementById("dashboardTeachSkills");
    const learnSkillsEl = document.getElementById("dashboardLearnSkills");
    const matchSummaryEl = document.getElementById("dashboardMatchSummary");
    const matchActionEl = document.getElementById("dashboardMatchAction");
    const activityListEl = document.getElementById("dashboardActivityList");

    function showBanner(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    function renderSkillTags(container, skills, emptyText) {
        if (!container) {
            return;
        }
        if (!Array.isArray(skills) || skills.length === 0) {
            container.innerHTML =
                '<span style="opacity: 0.75;">' + api.escapeHtml(emptyText) + "</span>";
            return;
        }
        container.innerHTML = skills
            .map((skill) => {
                const label = api.escapeHtml(skill.name);
                const level = skill.proficiency
                    ? " (" + api.escapeHtml(skill.proficiency.toLowerCase()) + ")"
                    : "";
                return '<span title="' + label + level + '">' + label + "</span>";
            })
            .join("");
    }

    function formatRelativeTime(isoString) {
        if (!isoString) {
            return "";
        }
        const date = new Date(isoString);
        if (Number.isNaN(date.getTime())) {
            return "";
        }
        return date.toLocaleString(undefined, {
            month: "short",
            day: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    function renderActivities(activities) {
        if (!activityListEl) {
            return;
        }
        if (!Array.isArray(activities) || activities.length === 0) {
            activityListEl.innerHTML =
                '<div class="activity-item">' +
                '  <div class="activity-icon">✨</div>' +
                "  <div>" +
                "    <h4>No activity recorded yet</h4>" +
                "    <p>Add skills or send a connection request to start building your timeline.</p>" +
                "  </div>" +
                "</div>";
            return;
        }

        activityListEl.innerHTML = activities
            .map((item) => {
                const icon = api.escapeHtml(item.icon || "✨");
                const title = api.escapeHtml(item.title || "Update");
                const desc = api.escapeHtml(item.description || "");
                const timeText = formatRelativeTime(item.createdAt);
                const timeSuffix = timeText
                    ? ' <span style="opacity: 0.7; font-size: 12px;">· ' + api.escapeHtml(timeText) + "</span>"
                    : "";

                return (
                    '<div class="activity-item">' +
                    '  <div class="activity-icon">' + icon + "</div>" +
                    "  <div>" +
                    "    <h4>" + title + timeSuffix + "</h4>" +
                    "    <p>" + desc + "</p>" +
                    "  </div>" +
                    "</div>"
                );
            })
            .join("");
    }

    function renderMatchSummary(matchPage) {
        if (!matchSummaryEl || !matchPage) {
            return;
        }
        const total = Number(matchPage.totalElements) || 0;
        if (total === 0) {
            matchSummaryEl.textContent =
                "Add teaching and learning skills in your profile to unlock AI matches.";
            if (matchActionEl) {
                matchActionEl.textContent = "Check Matches →";
            }
            return;
        }
        const topMatch = Array.isArray(matchPage.content) && matchPage.content[0];
        if (topMatch) {
            matchSummaryEl.textContent =
                total +
                (total === 1 ? " compatible partner" : " compatible partners") +
                " found. Top match: " +
                topMatch.fullName +
                " (" +
                topMatch.matchScore +
                "%).";
        } else {
            matchSummaryEl.textContent =
                total + (total === 1 ? " compatible partner found." : " compatible partners found.");
        }
        if (matchActionEl) {
            matchActionEl.textContent = "View " + total + " Matches →";
        }
    }

    async function loadDashboard() {
        api.clearFeedback(feedbackEl);

        try {
            const [dashboard, matchPreview] = await Promise.all([
                api.get("/api/dashboard"),
                api.get("/api/matches?page=0&size=3").catch(() => null)
            ]);

            if (dashboard && dashboard.user) {
                api.updateStoredUser(dashboard.user);
                const firstName = (dashboard.user.fullName || "").trim().split(/\s+/)[0];
                if (welcomeHeadingEl) {
                    welcomeHeadingEl.textContent = firstName
                        ? "Welcome back, " + firstName + "! 👋"
                        : "Welcome back! 👋";
                }
                if (welcomeAvatarEl && dashboard.user.avatarEmoji) {
                    welcomeAvatarEl.textContent = dashboard.user.avatarEmoji;
                }
            }

            const stats = (dashboard && dashboard.stats) || {};
            if (teachCountEl) {
                teachCountEl.textContent = api.formatStatCount(stats.teachSkillCount);
            }
            if (learnCountEl) {
                learnCountEl.textContent = api.formatStatCount(stats.learnGoalCount);
            }
            if (connectionCountEl) {
                connectionCountEl.textContent = api.formatStatCount(stats.connectionCount);
            }
            if (connectionNoteEl) {
                const pending = Number(stats.pendingRequestCount) || 0;
                connectionNoteEl.textContent =
                    pending > 0
                        ? "People you've connected with (" + pending + " pending)"
                        : "People you've connected with";
            }

            renderSkillTags(
                teachSkillsEl,
                dashboard && dashboard.teachSkills,
                "No teaching skills added yet"
            );
            renderSkillTags(
                learnSkillsEl,
                dashboard && dashboard.learnSkills,
                "No learning goals added yet"
            );
            renderActivities(dashboard && dashboard.recentActivities);

            if (matchPreview) {
                renderMatchSummary(matchPreview);
            }
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
            renderSkillTags(teachSkillsEl, [], "Unable to load skills");
            renderSkillTags(learnSkillsEl, [], "Unable to load learning goals");
            renderActivities([]);
        }
    }

    loadDashboard();
})();

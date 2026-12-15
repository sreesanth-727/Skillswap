(function () {
    "use strict";

    const api = window.SkillSwapApi;
    if (!api || !api.requireAuth()) {
        return;
    }

    const feedbackEl = document.getElementById("profileFeedback");
    const profileAvatarEl = document.getElementById("profileAvatar");
    const profileNameEl = document.getElementById("profileName");
    const profileEmailEl = document.getElementById("profileEmail");
    const profileHeroBioEl = document.getElementById("profileHeroBio");
    const profileAboutTextEl = document.getElementById("profileAboutText");

    const statTeachCountEl = document.getElementById("statTeachCount");
    const statLearnCountEl = document.getElementById("statLearnCount");
    const statConnectionCountEl = document.getElementById("statConnectionCount");

    const toggleEditProfileBtn = document.getElementById("toggleEditProfileBtn");
    const cancelEditProfileBtn = document.getElementById("cancelEditProfileBtn");
    const editProfileForm = document.getElementById("editProfileForm");
    const editFullNameInput = document.getElementById("editFullName");
    const editAvatarSelect = document.getElementById("editAvatarEmoji");
    const editBioInput = document.getElementById("editBio");
    const saveProfileBtn = document.getElementById("saveProfileBtn");

    const teachSkillsListEl = document.getElementById("teachSkillsList");
    const learnSkillsListEl = document.getElementById("learnSkillsList");
    const catalogDatalistEl = document.getElementById("skillCatalogOptions");

    const addTeachSkillForm = document.getElementById("addTeachSkillForm");
    const teachSkillNameInput = document.getElementById("teachSkillName");
    const teachSkillCategorySelect = document.getElementById("teachSkillCategory");
    const teachSkillProficiencySelect = document.getElementById("teachSkillProficiency");

    const addLearnSkillForm = document.getElementById("addLearnSkillForm");
    const learnSkillNameInput = document.getElementById("learnSkillName");
    const learnSkillCategorySelect = document.getElementById("learnSkillCategory");
    const learnSkillProficiencySelect = document.getElementById("learnSkillProficiency");

    let currentProfile = null;
    let catalogByLowerName = new Map();
    let isSavingProfile = false;
    let isAddingTeach = false;
    let isAddingLearn = false;

    function showBanner(message, type) {
        api.showFeedback(feedbackEl, message, type);
    }

    function renderProfileHero(profile) {
        currentProfile = profile;
        api.updateStoredUser(profile);

        if (profileAvatarEl) {
            profileAvatarEl.textContent = profile.avatarEmoji || "👨‍💻";
        }
        if (profileNameEl) {
            profileNameEl.textContent = profile.fullName || "SkillSwap Member";
        }
        if (profileEmailEl) {
            profileEmailEl.textContent = profile.email || "";
        }

        const bioText = profile.bio && profile.bio.trim()
            ? profile.bio
            : "No bio added yet. Click 'Edit Profile' to tell the community about yourself.";

        if (profileHeroBioEl) {
            profileHeroBioEl.textContent = bioText;
        }
        if (profileAboutTextEl) {
            profileAboutTextEl.textContent = bioText;
        }

        const stats = profile.stats || {};
        if (statTeachCountEl) {
            statTeachCountEl.textContent = api.formatStatCount(stats.teachSkillCount);
        }
        if (statLearnCountEl) {
            statLearnCountEl.textContent = api.formatStatCount(stats.learnGoalCount);
        }
        if (statConnectionCountEl) {
            statConnectionCountEl.textContent = api.formatStatCount(stats.connectionCount);
        }
    }

    function populateEditForm(profile) {
        if (!profile) {
            return;
        }
        if (editFullNameInput) {
            editFullNameInput.value = profile.fullName || "";
        }
        if (editBioInput) {
            editBioInput.value = profile.bio || "";
        }
        if (editAvatarSelect) {
            const avatar = profile.avatarEmoji || "👨‍💻";
            const exists = Array.from(editAvatarSelect.options).some((opt) => opt.value === avatar);
            if (!exists) {
                const option = document.createElement("option");
                option.value = avatar;
                option.textContent = avatar;
                editAvatarSelect.appendChild(option);
            }
            editAvatarSelect.value = avatar;
        }
    }

    function toggleEditForm(show) {
        if (!editProfileForm) {
            return;
        }
        editProfileForm.style.display = show ? "grid" : "none";
        if (show && currentProfile) {
            populateEditForm(currentProfile);
        }
    }

    function renderSkillList(container, skills, emptyMessage) {
        if (!container) {
            return;
        }
        if (!Array.isArray(skills) || skills.length === 0) {
            container.innerHTML =
                '<p class="empty-skills-note">' + api.escapeHtml(emptyMessage) + "</p>";
            return;
        }

        container.innerHTML = skills
            .map((skill) => {
                const id = Number(skill.id);
                const name = api.escapeHtml(skill.name);
                const category = api.escapeHtml(skill.category || "other");
                const proficiency = skill.proficiency || "INTERMEDIATE";

                return (
                    '<div class="skill-pill-item" data-user-skill-id="' + id + '">' +
                    '  <span title="Category: ' + category + '">' + name + "</span>" +
                    '  <select class="skill-pill-select" data-action="update-proficiency" data-id="' + id + '" aria-label="Proficiency for ' + name + '">' +
                    '    <option value="BEGINNER"' + (proficiency === "BEGINNER" ? " selected" : "") + ">Beginner</option>" +
                    '    <option value="INTERMEDIATE"' + (proficiency === "INTERMEDIATE" ? " selected" : "") + ">Intermediate</option>" +
                    '    <option value="ADVANCED"' + (proficiency === "ADVANCED" ? " selected" : "") + ">Advanced</option>" +
                    "  </select>" +
                    '  <button type="button" class="skill-pill-remove" data-action="delete-skill" data-id="' + id + '" data-name="' + name + '" aria-label="Remove ' + name + '">&times;</button>' +
                    "</div>"
                );
            })
            .join("");
    }

    function updateSkillCounts(teachSkills, learnSkills) {
        if (statTeachCountEl) {
            statTeachCountEl.textContent = api.formatStatCount(teachSkills.length);
        }
        if (statLearnCountEl) {
            statLearnCountEl.textContent = api.formatStatCount(learnSkills.length);
        }
    }

    async function refreshMySkills() {
        const mySkills = await api.get("/api/skills/me");
        const teachSkills = (mySkills && mySkills.teachSkills) || [];
        const learnSkills = (mySkills && mySkills.learnSkills) || [];

        renderSkillList(
            teachSkillsListEl,
            teachSkills,
            "You haven't added any teaching skills yet. Add one below!"
        );
        renderSkillList(
            learnSkillsListEl,
            learnSkills,
            "You haven't added any learning goals yet. Add one below!"
        );
        updateSkillCounts(teachSkills, learnSkills);
    }

    async function loadCatalog() {
        try {
            const catalog = await api.get("/api/skills");
            if (!Array.isArray(catalog) || !catalogDatalistEl) {
                return;
            }
            catalogByLowerName = new Map();
            catalogDatalistEl.innerHTML = catalog
                .map((skill) => {
                    if (skill.name) {
                        catalogByLowerName.set(skill.name.toLowerCase(), skill.category || "other");
                    }
                    return '<option value="' + api.escapeHtml(skill.name) + '"></option>';
                })
                .join("");
        } catch (_err) {
            // Catalog autocomplete is optional enhancement; keep manual entry working.
        }
    }

    function bindCatalogCategoryHint(inputEl, categorySelectEl) {
        if (!inputEl || !categorySelectEl) {
            return;
        }
        inputEl.addEventListener("input", () => {
            const matchedCategory = catalogByLowerName.get(inputEl.value.trim().toLowerCase());
            if (matchedCategory) {
                const hasOption = Array.from(categorySelectEl.options).some(
                    (opt) => opt.value === matchedCategory
                );
                if (hasOption) {
                    categorySelectEl.value = matchedCategory;
                }
            }
        });
    }

    async function handleAddSkill(event, skillType, nameInput, categorySelect, proficiencySelect, flagSetter, flagGetter) {
        event.preventDefault();
        if (flagGetter()) {
            return;
        }

        const skillName = (nameInput.value || "").trim();
        if (!skillName) {
            showBanner("Please enter a skill name.", "error");
            return;
        }

        const submitBtn = event.target.querySelector('button[type="submit"]');
        flagSetter(true);
        api.setButtonLoading(submitBtn, true, "Adding...");
        api.clearFeedback(feedbackEl);

        try {
            await api.post("/api/skills/me", {
                skillName,
                category: categorySelect.value,
                skillType,
                proficiency: proficiencySelect.value
            });

            nameInput.value = "";
            await refreshMySkills();
            await loadCatalog();
            showBanner("Added '" + skillName + "' to your skills.", "success");
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
        } finally {
            flagSetter(false);
            api.setButtonLoading(submitBtn, false);
        }
    }

    async function handleSkillContainerChange(event) {
        const target = event.target;
        if (!target || target.dataset.action !== "update-proficiency") {
            return;
        }
        const id = target.dataset.id;
        const newProficiency = target.value;
        target.disabled = true;
        api.clearFeedback(feedbackEl);

        try {
            await api.put("/api/skills/me/" + encodeURIComponent(id), {
                proficiency: newProficiency
            });
            showBanner("Updated skill proficiency.", "success");
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
            await refreshMySkills();
        } finally {
            target.disabled = false;
        }
    }

    async function handleSkillContainerClick(event) {
        const button = event.target.closest('button[data-action="delete-skill"]');
        if (!button) {
            return;
        }
        const id = button.dataset.id;
        const skillName = button.dataset.name || "this skill";
        button.disabled = true;
        api.clearFeedback(feedbackEl);

        try {
            await api.del("/api/skills/me/" + encodeURIComponent(id));
            await refreshMySkills();
            showBanner("Removed '" + skillName + "'.", "success");
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
            button.disabled = false;
        }
    }

    if (toggleEditProfileBtn) {
        toggleEditProfileBtn.addEventListener("click", () => {
            const isHidden = editProfileForm && editProfileForm.style.display === "none";
            toggleEditForm(isHidden);
        });
    }

    if (cancelEditProfileBtn) {
        cancelEditProfileBtn.addEventListener("click", () => {
            toggleEditForm(false);
            api.clearFeedback(feedbackEl);
        });
    }

    if (editProfileForm) {
        editProfileForm.addEventListener("submit", async (event) => {
            event.preventDefault();
            if (isSavingProfile) {
                return;
            }

            const fullName = (editFullNameInput.value || "").trim();
            const bio = (editBioInput.value || "").trim();
            const avatarEmoji = editAvatarSelect ? editAvatarSelect.value : "👨‍💻";

            if (fullName.length < 2) {
                showBanner("Full name must be at least 2 characters.", "error");
                return;
            }

            isSavingProfile = true;
            api.setButtonLoading(saveProfileBtn, true, "Saving...");
            api.clearFeedback(feedbackEl);

            try {
                const updatedProfile = await api.put("/api/profile/me", {
                    fullName,
                    bio,
                    avatarEmoji
                });
                renderProfileHero(updatedProfile);
                toggleEditForm(false);
                showBanner("Profile updated successfully!", "success");
            } catch (err) {
                showBanner(api.formatErrorMessage(err), "error");
            } finally {
                isSavingProfile = false;
                api.setButtonLoading(saveProfileBtn, false);
            }
        });
    }

    if (addTeachSkillForm) {
        addTeachSkillForm.addEventListener("submit", (event) =>
            handleAddSkill(
                event,
                "TEACH",
                teachSkillNameInput,
                teachSkillCategorySelect,
                teachSkillProficiencySelect,
                (v) => { isAddingTeach = v; },
                () => isAddingTeach
            )
        );
    }

    if (addLearnSkillForm) {
        addLearnSkillForm.addEventListener("submit", (event) =>
            handleAddSkill(
                event,
                "LEARN",
                learnSkillNameInput,
                learnSkillCategorySelect,
                learnSkillProficiencySelect,
                (v) => { isAddingLearn = v; },
                () => isAddingLearn
            )
        );
    }

    [teachSkillsListEl, learnSkillsListEl].forEach((listEl) => {
        if (!listEl) {
            return;
        }
        listEl.addEventListener("change", handleSkillContainerChange);
        listEl.addEventListener("click", handleSkillContainerClick);
    });

    bindCatalogCategoryHint(teachSkillNameInput, teachSkillCategorySelect);
    bindCatalogCategoryHint(learnSkillNameInput, learnSkillCategorySelect);

    async function initProfilePage() {
        api.clearFeedback(feedbackEl);
        try {
            const [profile] = await Promise.all([
                api.get("/api/profile/me"),
                loadCatalog()
            ]);
            renderProfileHero(profile);
            await refreshMySkills();
        } catch (err) {
            showBanner(api.formatErrorMessage(err), "error");
        }
    }

    initProfilePage();
})();

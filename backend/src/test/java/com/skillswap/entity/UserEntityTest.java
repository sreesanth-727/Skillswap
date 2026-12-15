package com.skillswap.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class UserEntityTest {

    @Test
    void passwordHashIsNeverExposedInToStringOrJson() {
        String secretHash = "$2a$10$sensitiveBcryptHashValueForTestingOnly";
        User user = new User("Arun Kumar", "arun@example.com", secretHash);
        user.onCreate();

        assertFalse(user.toString().contains(secretHash));
        assertFalse(user.toString().contains("passwordHash"));

        JsonMapper mapper = JsonMapper.builder().build();
        String json = mapper.writeValueAsString(user);

        assertFalse(json.contains(secretHash));
        assertFalse(json.contains("passwordHash"));
        assertTrue(json.contains("arun@example.com"));
        assertNotNull(user.getCreatedAt());
        assertNotNull(user.getUpdatedAt());
        assertEquals("👨‍💻", user.getAvatarEmoji());
    }

    @Test
    void entityDefaultsAndEnumsInitializeCleanly() {
        User requester = new User("Arun", "arun@example.com", "hash1");
        User recipient = new User("Priya", "priya@example.com", "hash2");
        Skill skill = new Skill("Python", null);
        skill.onCreate();

        assertEquals("other", skill.getCategory());

        UserSkill userSkill = new UserSkill(requester, skill, SkillType.TEACH, null);
        userSkill.onCreate();
        assertEquals(Proficiency.INTERMEDIATE, userSkill.getProficiency());
        assertEquals(SkillType.TEACH, userSkill.getSkillType());

        Connection connection = new Connection(requester, recipient, "Let's swap skills!");
        connection.onCreate();
        assertEquals(ConnectionStatus.PENDING, connection.getStatus());

        Activity activity = new Activity(requester, null, "Joined", "Welcome to SkillSwap");
        activity.onCreate();
        assertEquals("✨", activity.getIcon());
    }
}

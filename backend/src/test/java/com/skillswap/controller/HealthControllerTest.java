package com.skillswap.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Map;
import org.junit.jupiter.api.Test;

class HealthControllerTest {

    @Test
    void healthReturnsUpWithConfiguredAiProvider() {
        HealthController controller = new HealthController("local");
        Map<String, Object> response = controller.health();

        assertEquals("UP", response.get("status"));
        assertEquals("skillswap-backend", response.get("service"));
        assertEquals("local", response.get("aiProvider"));
        assertNotNull(response.get("timestamp"));
    }
}

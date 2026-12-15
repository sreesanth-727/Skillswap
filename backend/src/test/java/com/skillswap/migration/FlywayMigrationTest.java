package com.skillswap.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class FlywayMigrationTest {

    private static final Pattern FLYWAY_VERSIONED_SQL =
        Pattern.compile("^V(\\d+(?:_\\d+)*)__([A-Za-z0-9_]+)\\.sql$");

    @Test
    void flywayMigrationsFollowNamingAndCompatibilityRules() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:db/migration/*.sql");

        assertEquals(2, resources.length);
        List<String> filenames = Arrays.stream(resources)
            .map(Resource::getFilename)
            .sorted()
            .toList();

        assertEquals(List.of("V1__init_schema.sql", "V2__seed_skills.sql"), filenames);

        for (Resource resource : resources) {
            String filename = resource.getFilename();
            assertNotNull(filename);
            Matcher matcher = FLYWAY_VERSIONED_SQL.matcher(filename);
            assertTrue(matcher.matches(), "Invalid Flyway migration filename: " + filename);
            MigrationVersion version = MigrationVersion.fromVersion(matcher.group(1));
            assertNotNull(version);
        }

        String v2Sql = Arrays.stream(resources)
            .filter(r -> "V2__seed_skills.sql".equals(r.getFilename()))
            .findFirst()
            .orElseThrow()
            .getContentAsString(StandardCharsets.UTF_8);

        assertTrue(v2Sql.contains("INSERT IGNORE INTO skills (name, category)"));
        assertTrue(v2Sql.contains("'programming'"));
        assertTrue(v2Sql.contains("'design'"));
        assertTrue(v2Sql.contains("'business'"));
        assertTrue(v2Sql.contains("'data'"));
        assertFalse(v2Sql.toLowerCase().contains("password"));
    }
}

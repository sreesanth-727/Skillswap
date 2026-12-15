package com.skillswap.ai;

import com.skillswap.entity.Proficiency;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Local skill normalization, synonym mapping, and proficiency compatibility rules
 * used by {@link RuleBasedSkillMatcher}.
 */
public final class SkillTaxonomy {

    private static final Map<String, Set<String>> RELATED_SKILL_GROUPS = Map.ofEntries(
        Map.entry("ui/ux design", Set.of("design", "product design", "ux design", "ui design", "figma")),
        Map.entry("design", Set.of("ui/ux design", "product design", "graphic design", "figma")),
        Map.entry("product design", Set.of("ui/ux design", "design", "figma")),
        Map.entry("figma", Set.of("ui/ux design", "design", "product design")),
        Map.entry("digital marketing", Set.of("marketing", "growth marketing", "seo")),
        Map.entry("marketing", Set.of("digital marketing", "business strategy")),
        Map.entry("machine learning", Set.of("data science", "python", "ai", "deep learning")),
        Map.entry("data science", Set.of("machine learning", "data analysis", "python", "sql")),
        Map.entry("data analysis", Set.of("data science", "sql", "python")),
        Map.entry("javascript", Set.of("js", "typescript", "react", "node.js")),
        Map.entry("js", Set.of("javascript", "typescript", "react", "node.js")),
        Map.entry("typescript", Set.of("javascript", "react", "node.js")),
        Map.entry("react", Set.of("javascript", "typescript", "html", "css")),
        Map.entry("node.js", Set.of("javascript", "typescript")),
        Map.entry("java", Set.of("spring boot")),
        Map.entry("spring boot", Set.of("java", "sql")),
        Map.entry("sql", Set.of("mysql", "data analysis")),
        Map.entry("mysql", Set.of("sql")),
        Map.entry("html", Set.of("css", "react")),
        Map.entry("css", Set.of("html", "ui/ux design"))
    );

    private SkillTaxonomy() {
    }

    public static String normalize(String skillName) {
        return skillName == null ? "" : skillName.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Computes similarity in [0.0, 1.0] between two skill names:
     * 1.0 for exact match, 0.75 for known synonym/related skills, 0.0 otherwise.
     */
    public static double skillSimilarity(String skillA, String skillB) {
        String a = normalize(skillA);
        String b = normalize(skillB);
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        if (a.equals(b)) {
            return 1.0;
        }
        Set<String> relatedToA = RELATED_SKILL_GROUPS.getOrDefault(a, Set.of());
        Set<String> relatedToB = RELATED_SKILL_GROUPS.getOrDefault(b, Set.of());
        if (relatedToA.contains(b) || relatedToB.contains(a)) {
            return 0.75;
        }
        return 0.0;
    }

    /**
     * Evaluates how well a teacher's proficiency fits a learner's target level.
     */
    public static double proficiencyCompatibility(Proficiency teacherLevel, Proficiency learnerLevel) {
        int teacherRank = rankOf(teacherLevel);
        int learnerRank = rankOf(learnerLevel);
        int diff = teacherRank - learnerRank;

        if (diff >= 0) {
            return 1.0;
        }
        if (diff == -1) {
            return 0.80;
        }
        return 0.60;
    }

    private static int rankOf(Proficiency proficiency) {
        if (proficiency == null) {
            return 2;
        }
        return switch (proficiency) {
            case BEGINNER -> 1;
            case INTERMEDIATE -> 2;
            case ADVANCED -> 3;
        };
    }
}

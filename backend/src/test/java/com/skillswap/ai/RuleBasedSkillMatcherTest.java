package com.skillswap.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.skillswap.ai.SkillMatcherStrategy.MatchContext;
import com.skillswap.ai.SkillMatcherStrategy.MatchedCandidate;
import com.skillswap.ai.SkillMatcherStrategy.SkillEntry;
import com.skillswap.ai.SkillMatcherStrategy.UserSnapshot;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleBasedSkillMatcherTest {

    private final RuleBasedSkillMatcher matcher = new RuleBasedSkillMatcher();

    @Test
    void ranksTwoWayMatchAboveOneWayMatchesAndExcludesSelfAndNoMatches() {
        UserSnapshot me = snapshot(
            1L, "Current User",
            List.of(skill("Python", "programming", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Java", "programming", SkillType.LEARN, Proficiency.INTERMEDIATE))
        );

        UserSnapshot arunTwoWay = snapshot(
            2L, "Arun Kumar",
            List.of(skill("Java", "programming", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Python", "programming", SkillType.LEARN, Proficiency.INTERMEDIATE))
        );

        UserSnapshot rahulOneWayTeachMe = snapshot(
            3L, "Rahul",
            List.of(skill("Java", "programming", SkillType.TEACH, Proficiency.INTERMEDIATE)),
            List.of(skill("Figma", "design", SkillType.LEARN, Proficiency.BEGINNER))
        );

        UserSnapshot snehaOneWayLearnFromMe = snapshot(
            4L, "Sneha",
            List.of(skill("Public Speaking", "business", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Python", "programming", SkillType.LEARN, Proficiency.BEGINNER))
        );

        UserSnapshot unrelated = snapshot(
            5L, "Unrelated",
            List.of(skill("Public Speaking", "business", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Digital Marketing", "business", SkillType.LEARN, Proficiency.INTERMEDIATE))
        );

        List<MatchedCandidate> ranked = matcher.matchCandidates(
            new MatchContext(me, List.of(me, unrelated, snehaOneWayLearnFromMe, rahulOneWayTeachMe, arunTwoWay))
        );

        assertEquals(3, ranked.size());

        MatchedCandidate first = ranked.get(0);
        assertEquals(2L, first.candidate().userId());
        assertEquals(MatchType.TWO_WAY, first.matchType());
        assertTrue(first.matchScore() >= 75 && first.matchScore() <= 100);
        assertEquals(List.of("Java"), first.matchedSkillsYouLearn());
        assertEquals(List.of("Python"), first.matchedSkillsYouTeach());
        assertTrue(first.explanation().contains("Two-way match"));
        assertTrue(first.explanation().contains("Java"));
        assertTrue(first.explanation().contains("Python"));

        assertTrue(ranked.get(1).matchScore() < first.matchScore());
        assertEquals(MatchType.ONE_WAY, ranked.get(1).matchType());
        assertEquals(MatchType.ONE_WAY, ranked.get(2).matchType());
    }

    @Test
    void supportsRelatedTaxonomySkillsAndProficiencyScoring() {
        UserSnapshot me = snapshot(
            1L, "Sneha",
            List.of(),
            List.of(skill("Design", "design", SkillType.LEARN, Proficiency.ADVANCED))
        );

        UserSnapshot advancedMentor = snapshot(
            2L, "Priya Advanced",
            List.of(skill("UI/UX Design", "design", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of()
        );

        UserSnapshot beginnerMentor = snapshot(
            3L, "Beginner Mentor",
            List.of(skill("UI/UX Design", "design", SkillType.TEACH, Proficiency.BEGINNER)),
            List.of()
        );

        List<MatchedCandidate> ranked = matcher.matchCandidates(
            new MatchContext(me, List.of(beginnerMentor, advancedMentor))
        );

        assertEquals(2, ranked.size());
        assertEquals(2L, ranked.get(0).candidate().userId());
        assertEquals(MatchType.ONE_WAY, ranked.get(0).matchType());
        assertEquals(List.of("UI/UX Design"), ranked.get(0).matchedSkillsYouLearn());
        assertTrue(ranked.get(0).matchScore() > ranked.get(1).matchScore());
    }

    @Test
    void returnsEmptyListWhenNoSkillsOverlap() {
        UserSnapshot me = snapshot(
            1L, "User A",
            List.of(skill("Java", "programming", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Spring Boot", "programming", SkillType.LEARN, Proficiency.INTERMEDIATE))
        );
        UserSnapshot other = snapshot(
            2L, "User B",
            List.of(skill("Digital Marketing", "business", SkillType.TEACH, Proficiency.ADVANCED)),
            List.of(skill("Public Speaking", "business", SkillType.LEARN, Proficiency.BEGINNER))
        );

        List<MatchedCandidate> matches = matcher.matchCandidates(new MatchContext(me, List.of(other)));
        assertTrue(matches.isEmpty());
    }

    private UserSnapshot snapshot(
        Long id,
        String name,
        List<SkillEntry> teach,
        List<SkillEntry> learn
    ) {
        return new UserSnapshot(id, name, "👨‍💻", null, teach, learn);
    }

    private SkillEntry skill(String name, String category, SkillType type, Proficiency proficiency) {
        return SkillEntry.from(
            new UserSkillDto(1L, 1L, name, category, type, proficiency, Instant.now())
        );
    }
}

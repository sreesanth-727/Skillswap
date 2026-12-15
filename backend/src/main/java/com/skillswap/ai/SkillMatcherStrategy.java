package com.skillswap.ai;

import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Proficiency;
import java.util.List;

/**
 * Strategy contract for skill matching providers (e.g. local rule-based now, Gemini API later).
 */
public interface SkillMatcherStrategy {

    String providerName();

    List<MatchedCandidate> matchCandidates(MatchContext context);

    record SkillEntry(
        String name,
        String category,
        Proficiency proficiency,
        UserSkillDto originalDto
    ) {
        public static SkillEntry from(UserSkillDto dto) {
            return new SkillEntry(dto.name(), dto.category(), dto.proficiency(), dto);
        }
    }

    record UserSnapshot(
        Long userId,
        String fullName,
        String avatarEmoji,
        String bio,
        List<SkillEntry> teachSkills,
        List<SkillEntry> learnSkills
    ) {
    }

    record MatchContext(
        UserSnapshot currentUser,
        List<UserSnapshot> candidates
    ) {
    }

    record MatchedCandidate(
        UserSnapshot candidate,
        int matchScore,
        MatchType matchType,
        String explanation,
        String provider,
        List<String> matchedSkillsYouLearn,
        List<String> matchedSkillsYouTeach
    ) {
    }
}

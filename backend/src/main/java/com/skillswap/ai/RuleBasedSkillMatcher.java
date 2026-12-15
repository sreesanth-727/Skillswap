package com.skillswap.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Local deterministic rule-based skill matcher active when {@code skillswap.ai.provider=local}.
 * Scores candidates from 0 to 100 using bidirectional skill overlap, taxonomy similarity,
 * category alignment, and proficiency compatibility.
 */
@Service
@ConditionalOnProperty(name = "skillswap.ai.provider", havingValue = "local", matchIfMissing = true)
public class RuleBasedSkillMatcher implements SkillMatcherStrategy {

    public static final String PROVIDER_NAME = "local";
    private static final int MAX_REASON_LENGTH = 500;

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public List<MatchedCandidate> matchCandidates(MatchContext context) {
        if (context == null || context.currentUser() == null || context.candidates() == null) {
            return List.of();
        }

        UserSnapshot currentUser = context.currentUser();
        List<MatchedCandidate> results = new ArrayList<>();

        for (UserSnapshot candidate : context.candidates()) {
            if (candidate.userId().equals(currentUser.userId())) {
                continue;
            }
            scoreCandidate(currentUser, candidate).ifPresent(results::add);
        }

        results.sort(
            Comparator.comparingInt(MatchedCandidate::matchScore).reversed()
                .thenComparing(m -> m.matchType() == MatchType.TWO_WAY ? 0 : 1)
                .thenComparingInt(m -> -(m.matchedSkillsYouLearn().size() + m.matchedSkillsYouTeach().size()))
                .thenComparing(m -> m.candidate().fullName(), String.CASE_INSENSITIVE_ORDER)
        );
        return results;
    }

    private java.util.Optional<MatchedCandidate> scoreCandidate(
        UserSnapshot currentUser,
        UserSnapshot candidate
    ) {
        DirectionMatch teachMe = evaluateDirection(candidate.teachSkills(), currentUser.learnSkills());
        DirectionMatch learnFromMe = evaluateDirection(currentUser.teachSkills(), candidate.learnSkills());

        boolean hasTeachMe = !teachMe.matchedTeacherSkills().isEmpty();
        boolean hasLearnFromMe = !learnFromMe.matchedTeacherSkills().isEmpty();

        if (!hasTeachMe && !hasLearnFromMe) {
            return java.util.Optional.empty();
        }

        MatchType matchType = (hasTeachMe && hasLearnFromMe) ? MatchType.TWO_WAY : MatchType.ONE_WAY;
        int categoryBonus = computeCategoryBonus(currentUser, candidate, teachMe, learnFromMe);

        int rawScore;
        if (matchType == MatchType.TWO_WAY) {
            rawScore = 45
                + (int) Math.round(25.0 * teachMe.strength())
                + (int) Math.round(20.0 * learnFromMe.strength())
                + categoryBonus;
        } else {
            double activeStrength = Math.max(teachMe.strength(), learnFromMe.strength());
            rawScore = 20
                + (int) Math.round(45.0 * activeStrength)
                + categoryBonus;
        }

        int boundedScore = Math.max(0, Math.min(100, rawScore));
        String explanation = buildExplanation(
            candidate.fullName(),
            matchType,
            teachMe.matchedTeacherSkills(),
            learnFromMe.matchedTeacherSkills()
        );

        return java.util.Optional.of(new MatchedCandidate(
            candidate,
            boundedScore,
            matchType,
            explanation,
            PROVIDER_NAME,
            teachMe.matchedTeacherSkills(),
            learnFromMe.matchedTeacherSkills()
        ));
    }

    private DirectionMatch evaluateDirection(
        List<SkillEntry> teacherSkills,
        List<SkillEntry> learnerGoals
    ) {
        if (teacherSkills == null || teacherSkills.isEmpty() || learnerGoals == null || learnerGoals.isEmpty()) {
            return DirectionMatch.EMPTY;
        }

        List<String> matchedSkills = new ArrayList<>();
        double totalPairScore = 0.0;
        boolean categoryAligned = false;

        for (SkillEntry teacherSkill : teacherSkills) {
            double bestPairScore = 0.0;
            boolean bestCategoryAligned = false;

            for (SkillEntry learnerGoal : learnerGoals) {
                double similarity = SkillTaxonomy.skillSimilarity(teacherSkill.name(), learnerGoal.name());
                if (similarity <= 0.0) {
                    continue;
                }
                double proficiencyFactor = SkillTaxonomy.proficiencyCompatibility(
                    teacherSkill.proficiency(),
                    learnerGoal.proficiency()
                );
                double pairScore = similarity * proficiencyFactor;
                if (pairScore > bestPairScore) {
                    bestPairScore = pairScore;
                    bestCategoryAligned = sharesSpecificCategory(teacherSkill.category(), learnerGoal.category());
                }
            }

            if (bestPairScore > 0.0) {
                matchedSkills.add(teacherSkill.name());
                totalPairScore += bestPairScore;
                categoryAligned = categoryAligned || bestCategoryAligned;
            }
        }

        if (matchedSkills.isEmpty()) {
            return DirectionMatch.EMPTY;
        }

        double avgPairScore = totalPairScore / matchedSkills.size();
        double breadthBonus = Math.min(0.15, (matchedSkills.size() - 1) * 0.05);
        double strength = Math.min(1.0, avgPairScore * 0.85 + breadthBonus);

        return new DirectionMatch(List.copyOf(new LinkedHashSet<>(matchedSkills)), strength, categoryAligned);
    }

    private int computeCategoryBonus(
        UserSnapshot currentUser,
        UserSnapshot candidate,
        DirectionMatch teachMe,
        DirectionMatch learnFromMe
    ) {
        int bonus = 0;
        if (teachMe.categoryAligned() || learnFromMe.categoryAligned()) {
            bonus += 6;
        }

        Set<String> currentCategories = collectSpecificCategories(currentUser);
        Set<String> candidateCategories = collectSpecificCategories(candidate);
        currentCategories.retainAll(candidateCategories);
        if (!currentCategories.isEmpty()) {
            bonus += Math.min(4, currentCategories.size() * 2);
        }
        return Math.min(10, bonus);
    }

    private Set<String> collectSpecificCategories(UserSnapshot snapshot) {
        Set<String> categories = new LinkedHashSet<>();
        addCategories(categories, snapshot.teachSkills());
        addCategories(categories, snapshot.learnSkills());
        return categories;
    }

    private void addCategories(Set<String> target, List<SkillEntry> skills) {
        if (skills == null) {
            return;
        }
        for (SkillEntry skill : skills) {
            String normalized = SkillTaxonomy.normalize(skill.category());
            if (!normalized.isEmpty() && !"other".equals(normalized)) {
                target.add(normalized);
            }
        }
    }

    private boolean sharesSpecificCategory(String categoryA, String categoryB) {
        String a = SkillTaxonomy.normalize(categoryA);
        String b = SkillTaxonomy.normalize(categoryB);
        return !a.isEmpty() && !"other".equals(a) && a.equals(b);
    }

    private String buildExplanation(
        String candidateName,
        MatchType matchType,
        List<String> skillsTheyTeachMe,
        List<String> skillsTheyWantFromMe
    ) {
        String raw;
        if (matchType == MatchType.TWO_WAY) {
            raw = "Two-way match: " + candidateName + " can teach you "
                + joinSkills(skillsTheyTeachMe) + " and wants to learn "
                + joinSkills(skillsTheyWantFromMe) + " from you.";
        } else if (!skillsTheyTeachMe.isEmpty()) {
            raw = "One-way match: " + candidateName + " can teach you "
                + joinSkills(skillsTheyTeachMe) + ".";
        } else {
            raw = "One-way match: " + candidateName + " wants to learn "
                + joinSkills(skillsTheyWantFromMe) + ", which you can teach.";
        }
        if (raw.length() <= MAX_REASON_LENGTH) {
            return raw;
        }
        return raw.substring(0, MAX_REASON_LENGTH - 3) + "...";
    }

    private String joinSkills(List<String> skills) {
        return skills.stream().limit(3).collect(Collectors.joining(", "));
    }

    private record DirectionMatch(
        List<String> matchedTeacherSkills,
        double strength,
        boolean categoryAligned
    ) {
        static final DirectionMatch EMPTY = new DirectionMatch(List.of(), 0.0, false);
    }
}

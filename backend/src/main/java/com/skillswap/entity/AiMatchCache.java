package com.skillswap.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Cached AI skill match result mapped to {@code ai_match_cache}.
 */
@Entity
@Table(
    name = "ai_match_cache",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_ai_match_pair",
            columnNames = {"user_id", "matched_user_id"}
        )
    }
)
public class AiMatchCache {

    private static final String DEFAULT_PROVIDER = "local";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "matched_user_id", nullable = false)
    private User matchedUser;

    @Column(name = "match_score", nullable = false)
    private Integer matchScore;

    @Column(name = "match_type", nullable = false, length = 30)
    private String matchType;

    @Column(name = "ai_reason", nullable = false, length = 500)
    private String aiReason;

    @Column(name = "provider", nullable = false, length = 30)
    private String provider = DEFAULT_PROVIDER;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AiMatchCache() {
    }

    public AiMatchCache(
        User user,
        User matchedUser,
        Integer matchScore,
        String matchType,
        String aiReason,
        String provider
    ) {
        this.user = user;
        this.matchedUser = matchedUser;
        this.matchScore = matchScore;
        this.matchType = matchType;
        this.aiReason = aiReason;
        this.provider = (provider == null || provider.isBlank()) ? DEFAULT_PROVIDER : provider;
    }

    @PrePersist
    @PreUpdate
    void onSave() {
        this.updatedAt = Instant.now();
        if (this.provider == null || this.provider.isBlank()) {
            this.provider = DEFAULT_PROVIDER;
        }
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public User getMatchedUser() {
        return matchedUser;
    }

    public Integer getMatchScore() {
        return matchScore;
    }

    public void setMatchScore(Integer matchScore) {
        this.matchScore = matchScore;
    }

    public String getMatchType() {
        return matchType;
    }

    public void setMatchType(String matchType) {
        this.matchType = matchType;
    }

    public String getAiReason() {
        return aiReason;
    }

    public void setAiReason(String aiReason) {
        this.aiReason = aiReason;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AiMatchCache other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

package com.open.spring.mvc.usage;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * One row per page a signed-in person opens: who, which page and when (UTC). Feeds the usage view of Analytics.
 * Only the page path is kept, never its query string or anything typed on it.
 */
@Entity
@Table(name = "usage_events", indexes = {
        @Index(name = "ix_usage_events_person_id", columnList = "person_id"),
        @Index(name = "ix_usage_events_created_at", columnList = "created_at")
})
public class UsageEvent {

    public static final int PATH_MAX = 200;

    /** Columns for TableSupport.createIfMissing; must match the fields below. */
    static final String COLUMNS = "person_id BIGINT NOT NULL, "
            + "path VARCHAR(200) NOT NULL, "
            + "created_at TIMESTAMP NOT NULL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "person_id", nullable = false)
    private Long personId;

    @Column(name = "path", length = PATH_MAX, nullable = false)
    private String path;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected UsageEvent() {
    }

    public UsageEvent(Long personId, String path, LocalDateTime createdAt) {
        this.personId = personId;
        this.path = path;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getPersonId() { return personId; }
    public String getPath() { return path; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

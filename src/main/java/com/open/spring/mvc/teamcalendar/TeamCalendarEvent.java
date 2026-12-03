package com.open.spring.mvc.teamcalendar;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An event on the shared calendar of the Business and Education sites (the "calendar" feature). Kept apart from the
 * classroom calendar in mvc/slack, whose calendar_events table has a different shape.
 *
 * created_by_id is the Person's id with no foreign key, so deleting a person never fails because of their events;
 * an event whose author is gone simply shows no author.
 */
@Entity
@Table(name = "team_calendar_events")
public class TeamCalendarEvent {

    public static final int TITLE_MAX = 120;
    public static final int TEXT_MAX = 2000;
    public static final int PLACE_MAX = 120;

    /** Columns for TableSupport.createIfMissing; must match the fields below. */
    static final String COLUMNS = "title VARCHAR(120) NOT NULL, "
            + "description TEXT NOT NULL, "
            + "location VARCHAR(120) NOT NULL, "
            + "start_at TIMESTAMP NOT NULL, "
            + "end_at TIMESTAMP NULL, "
            + "all_day BOOLEAN NOT NULL, "
            + "created_by_id BIGINT NULL, "
            + "created_at TIMESTAMP NOT NULL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "title", length = TITLE_MAX, nullable = false)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description = "";

    @Column(name = "location", length = PLACE_MAX, nullable = false)
    private String location = "";

    @Column(name = "start_at", nullable = false)
    private LocalDateTime start;

    @Column(name = "end_at")
    private LocalDateTime end;

    @Column(name = "all_day", nullable = false)
    private boolean allDay;

    @Column(name = "created_by_id")
    private Long createdById;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public TeamCalendarEvent() {
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public LocalDateTime getStart() { return start; }
    public void setStart(LocalDateTime start) { this.start = start; }
    public LocalDateTime getEnd() { return end; }
    public void setEnd(LocalDateTime end) { this.end = end; }
    public boolean isAllDay() { return allDay; }
    public void setAllDay(boolean allDay) { this.allDay = allDay; }
    public Long getCreatedById() { return createdById; }
    public void setCreatedById(Long createdById) { this.createdById = createdById; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}

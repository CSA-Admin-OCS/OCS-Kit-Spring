package com.open.spring.mvc.teamcalendar;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamCalendarEventRepository extends JpaRepository<TeamCalendarEvent, Long> {

    /**
     * Events that overlap [from, to]: they start before the range ends and finish after it starts. An event with no
     * end is a moment, so it must start inside the range.
     */
    @Query("SELECT e FROM TeamCalendarEvent e WHERE e.start <= :to"
            + " AND ((e.end IS NULL AND e.start >= :from) OR (e.end IS NOT NULL AND e.end >= :from))"
            + " ORDER BY e.start ASC, e.id ASC")
    List<TeamCalendarEvent> findOverlapping(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}

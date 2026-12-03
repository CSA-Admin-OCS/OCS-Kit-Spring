package com.open.spring.mvc.teamcalendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.open.spring.mvc.person.Person;
import com.open.spring.system.ApiProblem;

/** The team calendar's body checks, time format and edit rule, the same as the Flask backend's calendar_api.py. */
class TeamCalendarServiceTest {

    @Test
    void readsIsoDatesAndTimesLikePython() {
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), IsoTimes.parse("2026-12-01"));
        assertEquals(LocalDateTime.of(2026, 12, 1, 9, 30), IsoTimes.parse("2026-12-01T09:30"));
        assertEquals(LocalDateTime.of(2026, 12, 1, 9, 30), IsoTimes.parse("2026-12-01T09:30:00Z"));
        assertEquals(LocalDateTime.of(2026, 12, 1, 23, 59), IsoTimes.parse("2026-12-01T23:59"));
        assertNull(IsoTimes.parse("next tuesday"));
        assertNull(IsoTimes.parse(42));
        assertEquals("2026-12-01T09:30:00", IsoTimes.format(LocalDateTime.of(2026, 12, 1, 9, 30)));
    }

    @Test
    void newEventNeedsTitleAndStart() {
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("start", "2026-12-01"), false));
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("title", "Standup"), false));
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean("not an object", false));
        Map<String, Object> ok = TeamCalendarService.clean(
                Map.of("title", " Standup ", "start", "2026-12-01T09:30", "all_day", false), false);
        assertEquals("Standup", ok.get("title"));
        assertEquals(LocalDateTime.of(2026, 12, 1, 9, 30), ok.get("start"));
    }

    @Test
    void updateMayLeaveFieldsOutAndClearEnd() {
        Map<String, Object> body = new HashMap<>();
        body.put("end", null);
        Map<String, Object> fields = TeamCalendarService.clean(body, true);
        assertTrue(fields.containsKey("end"));
        assertNull(fields.get("end"));
        assertFalse(fields.containsKey("title"));
    }

    @Test
    void rejectsBadFields() {
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("title", "x".repeat(121), "start", "2026-12-01"), false));
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("all_day", "yes"), true));
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("end", "soon"), true));
        assertThrows(ApiProblem.class, () -> TeamCalendarService.clean(Map.of("location", "x".repeat(121)), true));
    }

    @Test
    void authorAndStaffCanEdit() {
        Person author = person(1L);
        Person other = person(2L);
        TeamCalendarEvent event = new TeamCalendarEvent();
        event.setCreatedById(1L);
        assertTrue(TeamCalendarService.canEdit(event, author, false));
        assertFalse(TeamCalendarService.canEdit(event, other, false));
        assertTrue(TeamCalendarService.canEdit(event, other, true));
        assertFalse(TeamCalendarService.canEdit(event, null, true));
    }

    private static Person person(long id) {
        Person person = mock(Person.class);
        when(person.getId()).thenReturn(id);
        return person;
    }
}

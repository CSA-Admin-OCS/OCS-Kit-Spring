package com.open.spring.mvc.usage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.open.spring.mvc.person.Person;

/** Usage paths and the summary's shape, the same as the Flask backend's usage_api.py. */
class UsageServiceTest {

    @Test
    void keepsOnlyTheSitePath() {
        assertEquals("/business/posts/", UsageService.cleanPath("/business/posts/?tab=2#top"));
        assertNull(UsageService.cleanPath("https://example.org/"));
        assertNull(UsageService.cleanPath("//example.org/"));
        assertNull(UsageService.cleanPath("/" + "x".repeat(200)));
        assertNull(UsageService.cleanPath(7));
    }

    @Test
    void summarizesDaysPagesAndPeople() {
        LocalDate first = LocalDate.of(2026, 12, 1);
        List<UsageEvent> rows = List.of(
                new UsageEvent(1L, "/business/", first.atTime(9, 0)),
                new UsageEvent(1L, "/business/posts/", first.atTime(9, 5)),
                new UsageEvent(2L, "/business/", first.plusDays(2).atTime(12, 0)),
                new UsageEvent(99L, "/business/", first.plusDays(2).atTime(13, 0))); // a deleted person
        Person ada = mock(Person.class);
        when(ada.getUid()).thenReturn("ada");
        when(ada.getName()).thenReturn("Ada");
        Person bo = mock(Person.class);
        when(bo.getUid()).thenReturn("bo");
        when(bo.getName()).thenReturn("Bo");

        Map<String, Object> summary = UsageService.summarize(rows, first, 3, Map.of(1L, ada, 2L, bo));

        assertEquals(3, summary.get("days"));
        assertEquals(4, summary.get("total_views"));
        assertEquals(3, summary.get("active_people"));
        assertEquals(List.of(
                Map.of("date", "2026-12-01", "views", 2, "people", 1),
                Map.of("date", "2026-12-02", "views", 0, "people", 0),
                Map.of("date", "2026-12-03", "views", 2, "people", 2)), summary.get("daily"));
        assertEquals(List.of(Map.of("path", "/business/", "views", 3), Map.of("path", "/business/posts/", "views", 1)),
                summary.get("top_pages"));
        assertEquals(List.of(Map.of("uid", "ada", "name", "Ada", "views", 2), Map.of("uid", "bo", "name", "Bo", "views", 1)),
                summary.get("most_active"));
    }
}

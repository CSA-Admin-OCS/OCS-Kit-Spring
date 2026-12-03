package com.open.spring.mvc.usage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.PersonJpaRepository;
import com.open.spring.system.ApiProblem;
import com.open.spring.system.TableSupport;

/**
 * How the site is used, for the Analytics feature. Same rules as the Flask backend (api/usage_api.py): opening the
 * same page again within a minute counts once, and a summary covers 1 to 90 days.
 */
@Service
public class UsageService {

    static final int DEDUPE_SECONDS = 60;
    static final int MAX_DAYS = 90;
    static final int TOP_PAGES = 8;
    static final int TOP_PEOPLE = 5;

    private final UsageEventRepository events;
    private final PersonJpaRepository people;
    private final JdbcTemplate jdbc;
    private volatile boolean tableChecked;

    public UsageService(UsageEventRepository events, PersonJpaRepository people, JdbcTemplate jdbc) {
        this.events = events;
        this.people = people;
        this.jdbc = jdbc;
    }

    /** Records that the person opened a page. Returns false when it was already counted in the last minute. */
    @Transactional
    public boolean track(Object body, Person person) {
        ensureTable();
        String path = cleanPath(body instanceof Map<?, ?> map ? map.get("path") : null);
        if (path == null) {
            throw ApiProblem.badRequest("path must be a site path such as /business/posts/");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (events.existsByPersonIdAndPathAndCreatedAtGreaterThanEqual(person.getId(), path, now.minusSeconds(DEDUPE_SECONDS))) {
            return false;
        }
        events.save(new UsageEvent(person.getId(), path, now));
        return true;
    }

    /** Totals, a day-by-day series, top pages and most active people over the last {days} days (1 to 90). */
    public Map<String, Object> summary(String daysParam) {
        ensureTable();
        int days;
        try {
            days = daysParam == null ? 14 : Integer.parseInt(daysParam.strip());
        } catch (NumberFormatException e) {
            throw ApiProblem.badRequest("days must be a number");
        }
        days = Math.max(1, Math.min(days, MAX_DAYS));
        LocalDate first = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1L);
        List<UsageEvent> rows = events.findByCreatedAtGreaterThanEqual(first.atStartOfDay());
        Set<Long> ids = rows.stream().map(UsageEvent::getPersonId).collect(Collectors.toSet());
        Map<Long, Person> names = ids.isEmpty() ? Map.of()
                : people.findAllById(ids).stream().collect(Collectors.toMap(Person::getId, Function.identity()));
        return summarize(rows, first, days, names);
    }

    /** The summary of {rows}, all on or after {first}. People who no longer exist are left out of most_active. */
    static Map<String, Object> summarize(List<UsageEvent> rows, LocalDate first, int days, Map<Long, Person> names) {
        Map<LocalDate, Integer> viewsPerDay = new HashMap<>();
        Map<LocalDate, Set<Long>> peoplePerDay = new HashMap<>();
        Map<String, Integer> perPage = new HashMap<>();
        Map<Long, Integer> perPerson = new HashMap<>();
        for (UsageEvent row : rows) {
            LocalDate day = row.getCreatedAt().toLocalDate();
            viewsPerDay.merge(day, 1, Integer::sum);
            peoplePerDay.computeIfAbsent(day, d -> new HashSet<>()).add(row.getPersonId());
            perPage.merge(row.getPath(), 1, Integer::sum);
            perPerson.merge(row.getPersonId(), 1, Integer::sum);
        }

        List<Map<String, Object>> daily = new ArrayList<>();
        for (int offset = 0; offset < days; offset++) {
            LocalDate day = first.plusDays(offset);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString());
            point.put("views", viewsPerDay.getOrDefault(day, 0));
            point.put("people", peoplePerDay.getOrDefault(day, Set.of()).size());
            daily.add(point);
        }

        List<Map<String, Object>> topPages = perPage.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_PAGES)
                .map(e -> {
                    Map<String, Object> page = new LinkedHashMap<>();
                    page.put("path", e.getKey());
                    page.put("views", e.getValue());
                    return page;
                })
                .toList();

        List<Map<String, Object>> mostActive = perPerson.entrySet().stream()
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey(Comparator.naturalOrder())))
                .limit(TOP_PEOPLE)
                .filter(e -> names.containsKey(e.getKey()))
                .map(e -> {
                    Person person = names.get(e.getKey());
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("uid", person.getUid());
                    entry.put("name", person.getName());
                    entry.put("views", e.getValue());
                    return entry;
                })
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("total_views", rows.size());
        out.put("active_people", perPerson.size());
        out.put("daily", daily);
        out.put("top_pages", topPages);
        out.put("most_active", mostActive);
        return out;
    }

    /** A site path like /business/posts/, or null. Drops any query string or fragment. */
    static String cleanPath(Object value) {
        if (!(value instanceof String raw)) {
            return null;
        }
        String path = raw.split("\\?", 2)[0].split("#", 2)[0].strip();
        if (!path.startsWith("/") || path.startsWith("//") || path.length() > UsageEvent.PATH_MAX) {
            return null;
        }
        return path;
    }

    private void ensureTable() {
        if (!tableChecked) {
            TableSupport.createIfMissing(jdbc, "usage_events", UsageEvent.COLUMNS);
            tableChecked = true;
        }
    }
}

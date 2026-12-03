package com.open.spring.mvc.teamcalendar;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.PersonJpaRepository;
import com.open.spring.system.ApiProblem;
import com.open.spring.system.TableSupport;

/**
 * The shared team calendar: everyone signed in sees every event and adds their own; an event's author, staff and
 * admins may change or delete it. Same rules and limits as the Flask backend (api/calendar_api.py).
 */
@Service
public class TeamCalendarService {

    static final int MAX_RANGE_DAYS = 400; // one request never pulls more than about a year

    private final TeamCalendarEventRepository events;
    private final PersonJpaRepository people;
    private final JdbcTemplate jdbc;
    private volatile boolean tableChecked;

    public TeamCalendarService(TeamCalendarEventRepository events, PersonJpaRepository people, JdbcTemplate jdbc) {
        this.events = events;
        this.people = people;
        this.jdbc = jdbc;
    }

    /** Events overlapping [start, end]. Without start: from 31 days ago; without end: 93 days after start. */
    public List<Map<String, Object>> list(String startParam, String endParam, Person viewer, boolean viewerIsStaff) {
        ensureTable();
        LocalDateTime start = IsoTimes.parse(startParam);
        if (start == null) {
            start = LocalDateTime.now(ZoneOffset.UTC).toLocalDate().atStartOfDay().minusDays(31);
        }
        LocalDateTime end = IsoTimes.parse(endParam);
        if (end == null) {
            end = start.plusDays(93);
        }
        if (end.isBefore(start)) {
            throw ApiProblem.badRequest("end is before start");
        }
        if (Duration.between(start, end).toDays() > MAX_RANGE_DAYS) {
            throw ApiProblem.badRequest("Ask for at most " + MAX_RANGE_DAYS + " days at a time");
        }
        List<TeamCalendarEvent> rows = events.findOverlapping(start, end);
        Map<Long, Person> authors = authorsOf(rows);
        return rows.stream().map(e -> read(e, authors.get(e.getCreatedById()), viewer, viewerIsStaff)).toList();
    }

    @Transactional
    public Map<String, Object> create(Object body, Person author) {
        ensureTable();
        Map<String, Object> fields = clean(body, false);
        TeamCalendarEvent event = new TeamCalendarEvent();
        event.setDescription("");
        event.setLocation("");
        apply(event, fields);
        if (event.getEnd() != null && event.getEnd().isBefore(event.getStart())) {
            throw ApiProblem.badRequest("end is before start");
        }
        event.setCreatedById(author.getId());
        event.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        return read(events.save(event), author, author, false);
    }

    @Transactional
    public Map<String, Object> update(long id, Object body, Person viewer, boolean viewerIsStaff) {
        TeamCalendarEvent event = findEditable(id, viewer, viewerIsStaff);
        Map<String, Object> fields = clean(body, true);
        LocalDateTime start = fields.containsKey("start") ? (LocalDateTime) fields.get("start") : event.getStart();
        LocalDateTime end = fields.containsKey("end") ? (LocalDateTime) fields.get("end") : event.getEnd();
        if (end != null && end.isBefore(start)) {
            throw ApiProblem.badRequest("end is before start"); // checked before anything changes
        }
        apply(event, fields);
        TeamCalendarEvent saved = events.save(event);
        Person author = saved.getCreatedById() == null ? null : people.findById(saved.getCreatedById()).orElse(null);
        return read(saved, author, viewer, viewerIsStaff);
    }

    @Transactional
    public void delete(long id, Person viewer, boolean viewerIsStaff) {
        events.delete(findEditable(id, viewer, viewerIsStaff));
    }

    private TeamCalendarEvent findEditable(long id, Person viewer, boolean viewerIsStaff) {
        ensureTable();
        TeamCalendarEvent event = events.findById(id).orElseThrow(() -> ApiProblem.notFound("Event not found"));
        if (!canEdit(event, viewer, viewerIsStaff)) {
            throw ApiProblem.forbidden("Only its author, staff or an admin can change this event");
        }
        return event;
    }

    /** The person who made an event, and anyone who runs the site (staff and admins), may change it. */
    static boolean canEdit(TeamCalendarEvent event, Person viewer, boolean viewerIsStaff) {
        if (viewer == null) {
            return false;
        }
        return viewerIsStaff || Objects.equals(event.getCreatedById(), viewer.getId());
    }

    /** The event as the Pages sites read it; can_edit says whether the viewer may change or delete it. */
    static Map<String, Object> read(TeamCalendarEvent e, Person author, Person viewer, boolean viewerIsStaff) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", e.getId());
        out.put("title", e.getTitle());
        out.put("description", e.getDescription());
        out.put("location", e.getLocation());
        out.put("start", IsoTimes.format(e.getStart()));
        out.put("end", IsoTimes.format(e.getEnd()));
        out.put("all_day", e.isAllDay());
        out.put("created_by", author == null ? null : author.getUid());
        out.put("created_by_name", author == null ? null : author.getName());
        out.put("can_edit", canEdit(e, viewer, viewerIsStaff));
        return out;
    }

    /**
     * Checks a request body. partial lets an update leave fields out. Returns only the fields given (title,
     * description, location, start, end, all_day), cleaned; throws ApiProblem with a message for the user.
     */
    static Map<String, Object> clean(Object body, boolean partial) {
        if (!(body instanceof Map<?, ?> map)) {
            throw ApiProblem.badRequest("Request body must be a JSON object");
        }
        Map<String, Object> out = new HashMap<>();
        if (map.containsKey("title") || !partial) {
            if (!(map.get("title") instanceof String title) || title.isBlank()) {
                throw ApiProblem.badRequest("title is required");
            }
            if (title.strip().length() > TeamCalendarEvent.TITLE_MAX) {
                throw ApiProblem.badRequest("title is at most " + TeamCalendarEvent.TITLE_MAX + " characters");
            }
            out.put("title", title.strip());
        }
        for (Map.Entry<String, Integer> text : Map.of("description", TeamCalendarEvent.TEXT_MAX,
                "location", TeamCalendarEvent.PLACE_MAX).entrySet()) {
            if (map.containsKey(text.getKey())) {
                Object value = map.get(text.getKey());
                if (value == null) {
                    value = "";
                }
                if (!(value instanceof String s) || s.length() > text.getValue()) {
                    throw ApiProblem.badRequest(text.getKey() + " must be text of at most " + text.getValue() + " characters");
                }
                out.put(text.getKey(), s.strip());
            }
        }
        if (map.containsKey("start") || !partial) {
            LocalDateTime start = IsoTimes.parse(map.get("start"));
            if (start == null) {
                throw ApiProblem.badRequest("start must be an ISO date or date-time");
            }
            out.put("start", start);
        }
        if (map.containsKey("end")) {
            Object raw = map.get("end");
            boolean empty = raw == null || "".equals(raw);
            LocalDateTime end = empty ? null : IsoTimes.parse(raw);
            if (!empty && end == null) {
                throw ApiProblem.badRequest("end must be an ISO date or date-time");
            }
            out.put("end", end);
        }
        if (map.containsKey("all_day")) {
            if (!(map.get("all_day") instanceof Boolean allDay)) {
                throw ApiProblem.badRequest("all_day must be true or false");
            }
            out.put("all_day", allDay);
        }
        return out;
    }

    private static void apply(TeamCalendarEvent event, Map<String, Object> fields) {
        if (fields.containsKey("title")) event.setTitle((String) fields.get("title"));
        if (fields.containsKey("description")) event.setDescription((String) fields.get("description"));
        if (fields.containsKey("location")) event.setLocation((String) fields.get("location"));
        if (fields.containsKey("start")) event.setStart((LocalDateTime) fields.get("start"));
        if (fields.containsKey("end")) event.setEnd((LocalDateTime) fields.get("end"));
        if (fields.containsKey("all_day")) event.setAllDay((Boolean) fields.get("all_day"));
    }

    private Map<Long, Person> authorsOf(List<TeamCalendarEvent> rows) {
        Set<Long> ids = rows.stream().map(TeamCalendarEvent::getCreatedById).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return people.findAllById(ids).stream().collect(Collectors.toMap(Person::getId, p -> p));
    }

    private void ensureTable() {
        if (!tableChecked) {
            TableSupport.createIfMissing(jdbc, "team_calendar_events", TeamCalendarEvent.COLUMNS);
            tableChecked = true;
        }
    }
}

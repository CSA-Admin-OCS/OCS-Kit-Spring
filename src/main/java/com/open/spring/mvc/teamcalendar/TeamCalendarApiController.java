package com.open.spring.mvc.teamcalendar;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.SignedIn;
import com.open.spring.system.ApiProblem;

/**
 * The shared calendar of the Business and Education sites (events pages), same contract as the Flask backend:
 *
 *   GET    /api/calendar/events?start=YYYY-MM-DD&end=YYYY-MM-DD   signed in: {"events": [...]} overlapping the range
 *   POST   /api/calendar/events                                    signed in: add an event (201)
 *   PUT    /api/calendar/events/{id}                               its author, staff or an admin
 *   DELETE /api/calendar/events/{id}                               its author, staff or an admin
 *
 * The classroom calendar in mvc/slack keeps its own routes under /api/calendar. Its plain GET /api/calendar/events
 * (no start parameter, used by the classroom calendar page) still answers there; the GET here matches only when
 * start is given, which the Business and Education pages always send.
 */
@RestController
@RequestMapping("/api/calendar/events")
public class TeamCalendarApiController {

    private final TeamCalendarService calendar;
    private final SignedIn signedIn;

    public TeamCalendarApiController(TeamCalendarService calendar, SignedIn signedIn) {
        this.calendar = calendar;
        this.signedIn = signedIn;
    }

    @GetMapping(params = "start")
    public Map<String, Object> list(@RequestParam String start, @RequestParam(required = false) String end,
                                    Authentication auth) {
        Person viewer = signedIn.person(auth);
        return Map.of("events", calendar.list(start, end, viewer, SignedIn.isStaff(auth)));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) Object body, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(calendar.create(body, signedIn.person(auth)));
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody(required = false) Object body,
                                      Authentication auth) {
        return calendar.update(id, body, signedIn.person(auth), SignedIn.isStaff(auth));
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable long id, Authentication auth) {
        calendar.delete(id, signedIn.person(auth), SignedIn.isStaff(auth));
        return Map.of("message", "Event deleted");
    }

    @ExceptionHandler(ApiProblem.class)
    public ResponseEntity<Map<String, String>> problem(ApiProblem e) {
        return e.toResponse();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadableBody(HttpMessageNotReadableException e) {
        return ApiProblem.badRequest("Request body must be a JSON object").toResponse();
    }
}

package com.open.spring.mvc.usage;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.open.spring.mvc.person.SignedIn;
import com.open.spring.system.ApiProblem;

/**
 * Usage API for the Analytics feature, same contract as the Flask backend:
 *
 *   POST /api/usage/track              signed in: record that I opened a page   body: {"path": "/business/posts/"}
 *   GET  /api/usage/summary?days=14    staff or admin: totals, a daily series, top pages and most active people
 */
@RestController
@RequestMapping("/api/usage")
public class UsageApiController {

    private final UsageService usage;
    private final SignedIn signedIn;

    public UsageApiController(UsageService usage, SignedIn signedIn) {
        this.usage = usage;
        this.signedIn = signedIn;
    }

    @PostMapping("/track")
    public Map<String, Boolean> track(@RequestBody(required = false) Object body, Authentication auth) {
        return Map.of("recorded", usage.track(body, signedIn.person(auth)));
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@RequestParam(required = false) String days, Authentication auth) {
        signedIn.person(auth);
        if (!SignedIn.isStaff(auth)) {
            throw ApiProblem.forbidden("Only staff and admins can see usage");
        }
        return usage.summary(days);
    }

    @ExceptionHandler(ApiProblem.class)
    public ResponseEntity<Map<String, String>> problem(ApiProblem e) {
        return e.toResponse();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadableBody(HttpMessageNotReadableException e) {
        return ApiProblem.badRequest("path must be a site path such as /business/posts/").toResponse();
    }
}

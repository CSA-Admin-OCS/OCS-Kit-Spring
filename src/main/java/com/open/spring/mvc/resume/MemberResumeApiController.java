package com.open.spring.mvc.resume;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.open.spring.mvc.person.SignedIn;
import com.open.spring.system.ApiProblem;

/**
 * Resume API of the Business and Education sites, same contract as the Flask backend:
 *
 *   GET    /api/resume           signed in: my resume (empty if I have not written one)
 *   PUT    /api/resume           signed in: save my resume (the whole document)
 *   DELETE /api/resume           signed in: delete my resume
 *   GET    /api/resume/people    signed in: who has a resume, with their headline
 *   GET    /api/resume/{uid}     signed in: someone's resume
 *
 * The older GET/POST /api/resume/me in {@link ResumeApiController} still answers ("me" is matched before {uid}).
 */
@RestController
@RequestMapping("/api/resume")
public class MemberResumeApiController {

    private final MemberResumeService resumes;
    private final SignedIn signedIn;

    public MemberResumeApiController(MemberResumeService resumes, SignedIn signedIn) {
        this.resumes = resumes;
        this.signedIn = signedIn;
    }

    @GetMapping
    public Map<String, Object> mine(Authentication auth) {
        return resumes.mine(signedIn.person(auth));
    }

    @PutMapping
    public Map<String, Object> save(@RequestBody(required = false) Object body, Authentication auth) {
        return resumes.save(body, signedIn.person(auth));
    }

    @DeleteMapping
    public Map<String, String> delete(Authentication auth) {
        resumes.delete(signedIn.person(auth));
        return Map.of("message", "Resume deleted");
    }

    @GetMapping("/people")
    public Map<String, Object> people(Authentication auth) {
        signedIn.person(auth);
        return Map.of("people", resumes.people());
    }

    @GetMapping("/{uid}")
    public Map<String, Object> one(@PathVariable String uid, Authentication auth) {
        signedIn.person(auth);
        return resumes.of(uid);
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

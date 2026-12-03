package com.open.spring.mvc.resume;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.open.spring.system.ApiProblem;

/** The resume's checks, the same as the Flask backend's resume_api.py. */
class MemberResumeServiceTest {

    @Test
    void cleansAWholeResume() {
        Map<String, Object> out = MemberResumeService.clean(Map.of(
                "headline", " Engineer ",
                "skills", List.of("Java", "java", " SQL ", ""),
                "experience", List.of(
                        Map.of("role", "Developer", "company", "Acme"),
                        Map.of("role", "", "company", "")), // a blank form row is dropped
                "links", List.of(Map.of("label", "Site", "url", "https://example.org")),
                "ignored", "unknown keys are ignored"));
        assertEquals("Engineer", out.get("headline"));
        assertEquals("", out.get("summary"));
        assertEquals(List.of("Java", "SQL"), out.get("skills"));
        assertEquals(1, ((List<?>) out.get("experience")).size());
        assertEquals(Map.of("role", "Developer", "company", "Acme", "start", "", "end", "", "details", ""),
                ((List<?>) out.get("experience")).get(0));
        assertEquals(List.of(), out.get("education"));
    }

    @Test
    void rejectsBadResumes() {
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(List.of()));
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(Map.of("headline", "x".repeat(121))));
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(Map.of("skills", "Java")));
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(Map.of("experience", List.of(Map.of("company", "Acme")))));
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(Map.of("links", List.of(Map.of("label", "x", "url", "javascript:alert(1)")))));
        assertThrows(ApiProblem.class, () -> MemberResumeService.clean(Map.of("education", List.of("Harvard"))));
    }
}

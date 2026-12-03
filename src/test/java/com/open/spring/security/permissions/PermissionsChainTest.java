package com.open.spring.security.permissions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.open.spring.security.JwtAuthenticationEntryPoint;
import com.open.spring.security.JwtRequestFilter;
import com.open.spring.security.RateLimitFilter;
import com.open.spring.security.SecurityConfig;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

/** The real API security chain, deciding from the real permissions.json: 401 when nobody is signed in, 403 when the level is too low. */
@WebMvcTest(controllers = PermissionsChainTest.Probe.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, RateLimitFilter.class, PermissionsChainTest.Probe.class})
@TestPropertySource(properties = "kit.cors-origins=http://localhost:4500")
class PermissionsChainTest {

    /** One route at each level, using routes that really are in permissions.json, and one that is not. */
    @RestController
    static class Probe {
        @GetMapping("/api/kit/brand")
        String publicRoute() {
            return "ok";
        }

        @GetMapping("/api/calendar/events")
        String memberRoute() {
            return "ok";
        }

        @PostMapping("/api/quests/create")
        String staffRoute() {
            return "ok";
        }

        @DeleteMapping("/api/person/{id}")
        String adminRoute(@PathVariable String id) {
            return "ok";
        }

        @GetMapping("/api/kit/zz-not-in-the-file")
        String unlisted() {
            return "ok";
        }
    }

    /** A route that no entry in permissions.json covers (the test below checks that stays true). */
    private static final String UNLISTED = "/api/kit/zz-not-in-the-file";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtRequestFilter jwtRequestFilter;

    @BeforeEach
    void passThroughJwtFilter() throws Exception {
        doAnswer(invocation -> {
            ServletRequest request = invocation.getArgument(0);
            ServletResponse response = invocation.getArgument(1);
            FilterChain chain = invocation.getArgument(2);
            chain.doFilter(request, response);
            return null;
        }).when(jwtRequestFilter).doFilter(any(), any(), any());
    }

    @Test
    void anonymousReachesOnlyPublicRoutes() throws Exception {
        mvc.perform(get("/api/kit/brand")).andExpect(status().isOk());
        mvc.perform(get("/api/calendar/events")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/quests/create")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/person/7")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student", authorities = {"ROLE_USER", "ROLE_STUDENT"})
    void aMemberReachesMemberRoutesAndNoFurther() throws Exception {
        mvc.perform(get("/api/kit/brand")).andExpect(status().isOk());
        mvc.perform(get("/api/calendar/events")).andExpect(status().isOk());
        mvc.perform(post("/api/quests/create")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/person/7")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "teacher", authorities = {"ROLE_USER", "ROLE_TEACHER"})
    void staffReachesStaffRoutesButNotAdminOnes() throws Exception {
        mvc.perform(get("/api/calendar/events")).andExpect(status().isOk());
        mvc.perform(post("/api/quests/create")).andExpect(status().isOk());
        mvc.perform(delete("/api/person/7")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER", "ROLE_ADMIN"})
    void adminReachesEveryListedRoute() throws Exception {
        mvc.perform(get("/api/calendar/events")).andExpect(status().isOk());
        mvc.perform(post("/api/quests/create")).andExpect(status().isOk());
        mvc.perform(delete("/api/person/7")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER", "ROLE_ADMIN"})
    void aRouteInNoListIsClosedEvenForAdminAndTheAnswerSaysWhatToAdd() throws Exception {
        org.junit.jupiter.api.Assertions.assertTrue(PermissionPolicy.load().find("GET", UNLISTED).isEmpty(),
                "permissions.json now covers " + UNLISTED + "; pick another path for this test");
        mvc.perform(get(UNLISTED)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("GET " + UNLISTED)))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("permissions.json")));
    }

    @Test
    void anAnonymousCallerOfAnUnlistedRouteIsToldToSignIn() throws Exception {
        mvc.perform(get(UNLISTED)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student", authorities = {"ROLE_USER", "ROLE_STUDENT"})
    void aTooLowLevelGetsTheUsualForbiddenAnswer() throws Exception {
        mvc.perform(delete("/api/person/7")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not have permission to access this resource."));
    }
}

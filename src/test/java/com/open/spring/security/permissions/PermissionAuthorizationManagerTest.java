package com.open.spring.security.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** The decision for one request and one caller: who gets through, and who is told no. */
class PermissionAuthorizationManagerTest {

    private final PermissionAuthorizationManager manager = new PermissionAuthorizationManager(PermissionPolicy.parse("""
            {
              "public":     ["POST /authenticate"],
              "member":     ["GET /api/me", "POST /api/assignments/auto-create"],
              "staff":      ["POST /api/quests"],
              "admin":      ["DELETE /api/person/{id}"],
              "unreviewed": ["GET /api/open"],
              "grants":     {"POST /api/assignments/auto-create": ["ROLE_ASSIGNMENT_SYNC"]}
            }
            """));

    private static Authentication anonymous() {
        return new AnonymousAuthenticationToken("key", "anonymous", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));
    }

    private static Authentication signedIn(String... authorities) {
        return new UsernamePasswordAuthenticationToken("someone", "secret",
                Stream.of(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    private boolean may(Authentication caller, String method, String path) {
        return manager.check(() -> caller, new RequestAuthorizationContext(new MockHttpServletRequest(method, path))).isGranted();
    }

    @Test
    void anyoneMayMakeAPublicRequestAndAnUnreviewedOne() {
        assertTrue(may(anonymous(), "POST", "/authenticate"));
        assertTrue(may(signedIn("ROLE_STUDENT"), "POST", "/authenticate"));
        assertTrue(may(anonymous(), "GET", "/api/open"));
    }

    @Test
    void aMemberRequestNeedsASignedInAccountWithARole() {
        assertFalse(may(anonymous(), "GET", "/api/me"));
        assertTrue(may(signedIn("ROLE_USER"), "GET", "/api/me"));
        assertTrue(may(signedIn("ROLE_STUDENT"), "GET", "/api/me"));
        assertTrue(may(signedIn("ROLE_USER", "ROLE_STUDENT"), "GET", "/api/me"));
        // signed in, but with no role the levels know (a service account): no more than someone who is not signed in
        assertFalse(may(signedIn("ROLE_KIT"), "GET", "/api/me"));
        assertFalse(may(signedIn(), "GET", "/api/me"));
    }

    @Test
    void eachLevelReachesAsFarAsItsOwnAndNoFurther() {
        Authentication member = signedIn("ROLE_USER", "ROLE_STUDENT");
        Authentication staff = signedIn("ROLE_USER", "ROLE_TEACHER");
        Authentication admin = signedIn("ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER", "ROLE_ADMIN");

        assertFalse(may(member, "POST", "/api/quests"));
        assertFalse(may(member, "DELETE", "/api/person/7"));

        assertTrue(may(staff, "GET", "/api/me"));
        assertTrue(may(staff, "POST", "/api/quests"));
        assertFalse(may(staff, "DELETE", "/api/person/7"));

        assertTrue(may(admin, "GET", "/api/me"));
        assertTrue(may(admin, "POST", "/api/quests"));
        assertTrue(may(admin, "DELETE", "/api/person/7"));
    }

    @Test
    void anAccountThatHoldsOnlyAnAdminRoleStillCountsAsAdmin() {
        assertTrue(may(signedIn("ROLE_ADMIN"), "DELETE", "/api/person/7"));
        assertTrue(may(signedIn("ROLE_TEACHER"), "POST", "/api/quests"));
    }

    @Test
    void theStrongestRoleCounts() {
        assertTrue(may(signedIn("ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER"), "POST", "/api/quests"));
        assertFalse(may(signedIn("ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER"), "DELETE", "/api/person/7"));
    }

    @Test
    void aGrantLetsOneAuthorityThroughOneRequestOnly() {
        Authentication bot = signedIn("ROLE_ASSIGNMENT_SYNC");
        assertTrue(may(bot, "POST", "/api/assignments/auto-create"));
        assertFalse(may(bot, "GET", "/api/me"));
        assertFalse(may(bot, "POST", "/api/quests"));
        assertFalse(may(anonymous(), "POST", "/api/assignments/auto-create"));
    }

    @Test
    void aRequestInNoListIsClosedForEveryoneAndSaysWhatToAdd() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/never-listed");
        boolean admin = manager.check(() -> signedIn("ROLE_ADMIN"), new RequestAuthorizationContext(request)).isGranted();
        assertFalse(admin);
        Object why = request.getAttribute(PermissionAuthorizationManager.REFUSAL);
        assertNotNull(why);
        assertTrue(why.toString().contains("GET /api/never-listed"), why.toString());

        MockHttpServletRequest again = new MockHttpServletRequest("GET", "/api/never-listed");
        assertFalse(manager.check(() -> anonymous(), new RequestAuthorizationContext(again)).isGranted());
    }

    @Test
    void aRefusalForTheLevelDoesNotClaimTheEntryIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/quests");
        assertFalse(manager.check(() -> signedIn("ROLE_STUDENT"), new RequestAuthorizationContext(request)).isGranted());
        assertNull(request.getAttribute(PermissionAuthorizationManager.REFUSAL));
    }

    @Test
    void aPreflightIsNeverRefused() {
        assertTrue(may(anonymous(), "OPTIONS", "/api/never-listed"));
        assertTrue(may(anonymous(), "OPTIONS", "/api/quests"));
    }

    @Test
    void headFollowsGet() {
        assertFalse(may(anonymous(), "HEAD", "/api/me"));
        assertTrue(may(signedIn("ROLE_USER"), "HEAD", "/api/me"));
        assertTrue(may(anonymous(), "HEAD", "/api/open"));
        assertFalse(may(signedIn("ROLE_ADMIN"), "HEAD", "/api/quests"));   // POST only
    }

    @Test
    void aCallerThatIsNotAuthenticatedIsRefused() {
        UsernamePasswordAuthenticationToken notYet = UsernamePasswordAuthenticationToken.unauthenticated("someone", "secret");
        assertFalse(may(notYet, "GET", "/api/me"));
    }

    @Test
    void theApplicationsContextPathIsIgnored() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/kit/api/me");
        request.setContextPath("/kit");
        assertTrue(manager.check(() -> signedIn("ROLE_USER"), new RequestAuthorizationContext(request)).isGranted());
        assertEquals("/kit/api/me", request.getRequestURI());
    }
}

package com.open.spring.security.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

/**
 * permissions.json against the controllers: the check the Flask backend runs as {@code python -m permissions --check}.
 * A route in no list is closed (refused for everyone), so a route added without an entry would silently stop working;
 * this test fails first and says which entry to add.
 */
class PermissionsFileTest {

    private static final PermissionPolicy POLICY = PermissionPolicy.load();

    /** The routes the API security chain covers: everything under /api, and the sign-in route. */
    private static boolean isApiRoute(String pattern) {
        return pattern.equals("/api") || pattern.startsWith("/api/") || pattern.equals("/authenticate");
    }

    private static List<RouteScanner.Route> apiRoutes() {
        return RouteScanner.scan("com.open.spring").stream().filter(r -> isApiRoute(r.pattern())).toList();
    }

    /** Two handlers may share a method and route when they differ by a request parameter, so compare by the entry. */
    private static Set<String> distinctRequests(List<RouteScanner.Route> routes) {
        Set<String> requests = new LinkedHashSet<>();
        routes.forEach(r -> requests.add(r.request()));
        return requests;
    }

    @Test
    void theFileIsValid() {
        assertFalse(POLICY.entries().isEmpty());
    }

    @Test
    void everyApiRouteIsListed() {
        Set<String> listed = new TreeSet<>();
        POLICY.entries().forEach(e -> listed.add(e.request()));
        List<String> missing = new ArrayList<>();
        for (String request : distinctRequests(apiRoutes())) {
            if (!listed.contains(request)) {
                missing.add(request);
            }
        }
        assertTrue(missing.isEmpty(), () -> "These routes are in no list in " + PermissionPolicy.FILE
                + ", so they are closed. Add each one to the level it belongs at:\n  " + String.join("\n  ", missing));
    }

    @Test
    void noEntryIsStale() {
        Set<String> routes = distinctRequests(apiRoutes());
        List<String> stale = new ArrayList<>();
        for (PermissionPolicy.Entry entry : POLICY.entries()) {
            if (isApiRoute(entry.pattern()) && !routes.contains(entry.request())) {
                stale.add(entry.request());
            }
        }
        assertTrue(stale.isEmpty(), () -> "These entries in " + PermissionPolicy.FILE
                + " match no route any more. Remove them:\n  " + String.join("\n  ", stale));
    }

    @Test
    void everyRouteIsReachedByItsOwnEntry() {
        List<String> shadowed = new ArrayList<>();
        for (RouteScanner.Route route : apiRoutes()) {
            String path = route.pattern().replaceAll("\\{\\*[^}]*\\}", "x/y").replaceAll("\\{[^}]*\\}", "1")
                    .replace("**", "x").replace("*", "x");
            var found = POLICY.find(route.method(), path);
            if (found.isEmpty() || !sameRoute(found.get().pattern(), route.pattern())) {
                shadowed.add(route.request() + "  ->  " + found.map(PermissionPolicy.Entry::request).orElse("(no entry)"));
            }
        }
        assertTrue(shadowed.isEmpty(), () -> "A more specific entry covers these routes instead of their own:\n  "
                + String.join("\n  ", shadowed));
    }

    /** {@code /api/progress/{id}} and {@code /api/progress/{userId}} are one route: only the variable's name differs. */
    private static boolean sameRoute(String a, String b) {
        return unnamed(a).equals(unnamed(b));
    }

    private static String unnamed(String pattern) {
        return pattern.replaceAll("\\{\\*[^}]*\\}", "{*}").replaceAll("\\{[^}*][^}]*\\}", "{}");
    }

    @Test
    void signInIsPublicAndPinned() {
        PermissionPolicy.Entry signIn = POLICY.exact("POST", "/authenticate").orElseThrow();
        assertEquals(AccessLevel.PUBLIC, signIn.level());
        assertTrue(signIn.pinned());
        assertFalse(signIn.unreviewed());
    }

    @Test
    void adminAndKitManagementStayAtTheAdminLevel() {
        for (String request : List.of("GET /api/kit/admin", "PUT /api/kit/admin/features", "PUT /api/kit/admin/kit",
                "DELETE /api/kit/admin/kit", "PUT /api/kit/admin/brand", "DELETE /api/kit/admin/brand",
                "DELETE /api/person/{id}", "PUT /api/person/{id}")) {
            String[] parts = request.split(" ", 2);
            assertEquals(AccessLevel.ADMIN, POLICY.exact(parts[0], parts[1]).orElseThrow(() -> new AssertionError(request + " is not listed")).level(), request);
        }
    }

    @Test
    void theSyncAccountMayReachOnlyTheAssignmentRoute() {
        List<String> granted = new ArrayList<>();
        POLICY.entries().forEach(e -> {
            if (e.grants().contains("ROLE_ASSIGNMENT_SYNC")) {
                granted.add(e.request());
            }
        });
        assertEquals(List.of("POST /api/assignments/auto-create"), granted);
    }
}

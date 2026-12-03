package com.open.spring.security.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Reading permissions.json, and finding the entry that covers a request. */
class PermissionPolicyTest {

    private static final String SAMPLE = """
            {
              "public":     ["POST /authenticate", "GET /api/kit"],
              "member":     ["GET /api/jokes/**", "GET /api/person/{id}", "GET /api/things/special"],
              "staff":      ["POST /api/quests/**"],
              "admin":      ["DELETE /api/person/{id}", "GET /api/things/{id}", "GET /api/things/**"],
              "unreviewed": ["GET /api/open-for-now"],
              "pinned":     ["POST /authenticate"],
              "grants":     {"GET /api/jokes/**": ["ROLE_BOT"]}
            }
            """;

    private final PermissionPolicy policy = PermissionPolicy.parse(SAMPLE);

    @Test
    void eachRequestIsFoundAtItsLevel() {
        assertEquals(AccessLevel.PUBLIC, policy.find("GET", "/api/kit").orElseThrow().level());
        assertEquals(AccessLevel.MEMBER, policy.find("GET", "/api/jokes/1/rate").orElseThrow().level());
        assertEquals(AccessLevel.STAFF, policy.find("POST", "/api/quests/create").orElseThrow().level());
        assertEquals(AccessLevel.ADMIN, policy.find("DELETE", "/api/person/7").orElseThrow().level());
    }

    @Test
    void theMethodMatters() {
        assertTrue(policy.find("PUT", "/api/kit").isEmpty());
        assertTrue(policy.find("POST", "/api/kit").isEmpty());
        assertTrue(policy.find("GET", "/api/quests/create").isEmpty());
    }

    @Test
    void aRouteWithAVariableMatchesAnyValue() {
        assertEquals("/api/person/{id}", policy.find("GET", "/api/person/42").orElseThrow().pattern());
        assertTrue(policy.find("GET", "/api/person/42/extra").isEmpty());
    }

    @Test
    void theMostSpecificRouteWins() {
        assertEquals("/api/things/special", policy.find("GET", "/api/things/special").orElseThrow().pattern());
        assertEquals("/api/things/{id}", policy.find("GET", "/api/things/42").orElseThrow().pattern());
        assertEquals("/api/things/**", policy.find("GET", "/api/things/42/deep").orElseThrow().pattern());
        assertEquals(AccessLevel.MEMBER, policy.find("GET", "/api/things/special").orElseThrow().level());
        assertEquals(AccessLevel.ADMIN, policy.find("GET", "/api/things/42").orElseThrow().level());
    }

    @Test
    void anExactMethodBeatsAnyMethod() {
        PermissionPolicy p = PermissionPolicy.parse("{\"member\": [\"* /api/x\"], \"admin\": [\"DELETE /api/x\"]}");
        assertEquals(AccessLevel.ADMIN, p.find("DELETE", "/api/x").orElseThrow().level());
        assertEquals(AccessLevel.MEMBER, p.find("GET", "/api/x").orElseThrow().level());
        assertEquals(AccessLevel.MEMBER, p.find("PATCH", "/api/x").orElseThrow().level());
    }

    @Test
    void aTrailingSlashIsADifferentRoute() {
        assertTrue(policy.find("GET", "/api/kit/").isEmpty());
        assertTrue(policy.find("GET", "/api/kit").isPresent());
    }

    @Test
    void aRequestInNoListIsNotFound() {
        assertTrue(policy.find("GET", "/api/never-listed").isEmpty());
        assertTrue(policy.find("GET", "/").isEmpty());
    }

    @Test
    void unreviewedIsOpenButListedApart() {
        PermissionPolicy.Entry entry = policy.find("GET", "/api/open-for-now").orElseThrow();
        assertEquals(AccessLevel.PUBLIC, entry.level());
        assertTrue(entry.unreviewed());
        assertFalse(policy.find("GET", "/api/kit").orElseThrow().unreviewed());
    }

    @Test
    void pinnedAndGrantsAreRead() {
        assertTrue(policy.find("POST", "/authenticate").orElseThrow().pinned());
        assertFalse(policy.find("GET", "/api/kit").orElseThrow().pinned());
        assertEquals(java.util.Set.of("ROLE_BOT"), policy.find("GET", "/api/jokes/1").orElseThrow().grants());
        assertTrue(policy.find("GET", "/api/kit").orElseThrow().grants().isEmpty());
    }

    @Test
    void anEntryIsFoundByHowItIsWritten() {
        assertTrue(policy.exact("GET", "/api/things/{id}").isPresent());
        assertTrue(policy.exact("GET", "/api/things/1").isEmpty());
    }

    @Test
    void aMissingListIsEmpty() {
        PermissionPolicy p = PermissionPolicy.parse("{\"public\": [\"GET /a\"]}");
        assertEquals(1, p.entries().size());
        assertTrue(PermissionPolicy.parse("{}").entries().isEmpty());
    }

    @Test
    void anUnclearFileIsRefusedNamingEveryProblem() {
        String bad = """
                {
                  "public": ["GET /a", "GET /a"],
                  "member": ["FETCH /b", "GET nothing"],
                  "admin": "GET /c",
                  "sudo": [],
                  "pinned": ["GET /zzz"],
                  "grants": {"GET /yyy": ["ROLE_X"], "GET /a": ["admin"]}
                }
                """;
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> PermissionPolicy.parse(bad));
        String message = e.getMessage();
        assertTrue(message.contains("\"GET /a\" is listed twice"), message);
        assertTrue(message.contains("\"FETCH /b\""), message);
        assertTrue(message.contains("\"GET nothing\""), message);
        assertTrue(message.contains("admin must be a list"), message);
        assertTrue(message.contains("unknown key \"sudo\""), message);
        assertTrue(message.contains("pinned: \"GET /zzz\" is not listed"), message);
        assertTrue(message.contains("grants: \"GET /yyy\" is not listed"), message);
        assertTrue(message.contains("not an authority like ROLE_NAME"), message);
    }

    @Test
    void aRequestInTwoListsIsRefused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> PermissionPolicy.parse("{\"member\": [\"GET /a\"], \"admin\": [\"GET /a\"]}"));
        assertTrue(e.getMessage().contains("listed twice (in member and in admin)"), e.getMessage());
    }

    @Test
    void aRouteSpringCannotReadIsRefused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> PermissionPolicy.parse("{\"member\": [\"GET /a/**/b\"]}"));
        assertTrue(e.getMessage().contains("GET /a/**/b"), e.getMessage());
    }

    @Test
    void somethingThatIsNotAnObjectOrNotJsonIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> PermissionPolicy.parse("[\"GET /a\"]"));
        assertThrows(IllegalArgumentException.class, () -> PermissionPolicy.parse("{not json"));
    }

    @Test
    void theMessageForAnUnlistedRequestNamesTheEntryToAdd() {
        String message = PermissionPolicy.unlistedMessage("GET", "/api/new/thing");
        assertTrue(message.contains("GET /api/new/thing"), message);
        assertTrue(message.contains(PermissionPolicy.FILE), message);
    }
}

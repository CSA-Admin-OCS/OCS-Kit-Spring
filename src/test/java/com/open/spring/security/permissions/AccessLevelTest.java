package com.open.spring.security.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class AccessLevelTest {

    private static AccessLevel of(String... authorities) {
        return AccessLevel.ofAuthorities(java.util.stream.Stream.of(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    @Test
    void theBuiltInRolesStartAtTheirLevel() {
        assertEquals(AccessLevel.ADMIN, of("ROLE_ADMIN"));
        assertEquals(AccessLevel.STAFF, of("ROLE_TEACHER"));
        assertEquals(AccessLevel.MEMBER, of("ROLE_STUDENT"));
        assertEquals(AccessLevel.MEMBER, of("ROLE_USER"));
    }

    @Test
    void theStrongestAuthorityCounts() {
        assertEquals(AccessLevel.ADMIN, of("ROLE_USER", "ROLE_STUDENT", "ROLE_TEACHER", "ROLE_ADMIN"));
        assertEquals(AccessLevel.STAFF, of("ROLE_USER", "ROLE_TEACHER"));
    }

    @Test
    void anAuthorityTheLevelsDoNotKnowReachesNoFurtherThanPublic() {
        assertEquals(AccessLevel.PUBLIC, of("ROLE_KIT"));
        assertEquals(AccessLevel.PUBLIC, of("ROLE_ASSIGNMENT_SYNC"));
        assertEquals(AccessLevel.PUBLIC, of());
        assertEquals(AccessLevel.PUBLIC, AccessLevel.ofAuthorities(null));
        assertEquals(AccessLevel.MEMBER, of("ROLE_KIT", "ROLE_USER"));
    }

    @Test
    void aHigherLevelReachesEveryLowerOne() {
        assertTrue(AccessLevel.ADMIN.reaches(AccessLevel.STAFF));
        assertTrue(AccessLevel.STAFF.reaches(AccessLevel.MEMBER));
        assertTrue(AccessLevel.MEMBER.reaches(AccessLevel.PUBLIC));
        assertTrue(AccessLevel.STAFF.reaches(AccessLevel.STAFF));
        assertFalse(AccessLevel.MEMBER.reaches(AccessLevel.STAFF));
        assertFalse(AccessLevel.PUBLIC.reaches(AccessLevel.MEMBER));
    }

    @Test
    void levelsAreNamedAsInThePermissionsFile() {
        assertEquals(List.of("public", "member", "staff", "admin"),
                java.util.Arrays.stream(AccessLevel.values()).map(AccessLevel::id).toList());
        assertEquals(AccessLevel.STAFF, AccessLevel.fromId("staff"));
        assertNull(AccessLevel.fromId("unreviewed"));
        assertNull(AccessLevel.fromId("root"));
    }
}

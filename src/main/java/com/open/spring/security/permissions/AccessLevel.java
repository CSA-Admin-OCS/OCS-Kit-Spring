package com.open.spring.security.permissions;

import java.util.Collection;

import org.springframework.security.core.GrantedAuthority;

/**
 * How far up the permission levels a request needs, or a caller reaches. A higher level may do
 * everything a lower one may: admin reaches staff, staff reaches member, member reaches public.
 *
 * <p>These are the same four levels as the Flask backend's {@code permissions.json}. The kit's
 * three role ids (admin, staff, member) are the top three; {@link #PUBLIC} is anyone, signed in
 * or not. Each level is made of Spring authorities (see {@link #ofAuthorities}).
 */
public enum AccessLevel {
    PUBLIC("public"),
    MEMBER("member"),
    STAFF("staff"),
    ADMIN("admin");

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_TEACHER = "ROLE_TEACHER";
    public static final String ROLE_STUDENT = "ROLE_STUDENT";
    public static final String ROLE_USER = "ROLE_USER";

    private final String id;

    AccessLevel(String id) {
        this.id = id;
    }

    /** The name used for this level in permissions.json. */
    public String id() {
        return id;
    }

    /** True when a caller at this level may make a request that needs {@code required}. */
    public boolean reaches(AccessLevel required) {
        return ordinal() >= required.ordinal();
    }

    /** The level named {@code id} in permissions.json, or {@code null} when it is not a level. */
    public static AccessLevel fromId(String id) {
        for (AccessLevel level : values()) {
            if (level.id.equals(id)) {
                return level;
            }
        }
        return null;
    }

    /**
     * The level a signed-in caller reaches: admin for ROLE_ADMIN, staff for ROLE_TEACHER, member for
     * ROLE_USER or ROLE_STUDENT. A caller whose authorities are none of those (a service account, say)
     * reaches no more than someone who is not signed in. The strongest authority counts, so an account
     * that holds several roles gets the highest level they give.
     */
    public static AccessLevel ofAuthorities(Collection<? extends GrantedAuthority> authorities) {
        AccessLevel reached = PUBLIC;
        if (authorities == null) {
            return reached;
        }
        for (GrantedAuthority authority : authorities) {
            AccessLevel level = ofAuthority(authority.getAuthority());
            if (level.ordinal() > reached.ordinal()) {
                reached = level;
            }
        }
        return reached;
    }

    private static AccessLevel ofAuthority(String authority) {
        if (authority == null) {
            return PUBLIC;
        }
        return switch (authority) {
            case ROLE_ADMIN -> ADMIN;
            case ROLE_TEACHER -> STAFF;
            case ROLE_USER, ROLE_STUDENT -> MEMBER;
            default -> PUBLIC;
        };
    }
}

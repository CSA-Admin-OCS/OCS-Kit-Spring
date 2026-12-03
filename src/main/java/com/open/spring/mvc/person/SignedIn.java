package com.open.spring.mvc.person;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.open.spring.system.ApiProblem;

/**
 * The person making a request, for APIs that act on "my" data. Security has already required a signed-in user on
 * /api/**; this turns the JWT's uid into the Person and answers the role questions the Flask backend asks with
 * is_admin() and is_teacher(). Internal roles are the same in every kit: ROLE_TEACHER is the kit's staff role
 * (Teacher in Education, Manager in Business).
 */
@Component
public class SignedIn {

    private final PersonJpaRepository people;

    public SignedIn(PersonJpaRepository people) {
        this.people = people;
    }

    /** The signed-in Person; 401 when the request has no user or the account no longer exists. */
    public Person person(Authentication auth) {
        Person person = auth == null ? null : people.findByUid(auth.getName());
        if (person == null) {
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, "Sign in first");
        }
        return person;
    }

    /** Staff or admin: the people who run the site. */
    public static boolean isStaff(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_TEACHER".equals(a.getAuthority()));
    }
}

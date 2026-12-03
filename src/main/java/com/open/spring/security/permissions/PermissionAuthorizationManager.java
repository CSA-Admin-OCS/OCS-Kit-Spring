package com.open.spring.security.permissions;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.http.server.PathContainer;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.util.ServletRequestPathUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Decides every request on the API chain from {@code permissions.json}, in place of a hand-written list of rules.
 *
 * <p>What it does, in order:
 * <ol>
 *   <li>A CORS preflight ({@code OPTIONS}) is never refused here: the CORS filter answers it.
 *   <li>It finds the most specific entry for the request. {@code HEAD} uses the {@code GET} entry.
 *   <li>No entry: the request is closed. It is refused for everyone, and {@link #REFUSAL} on the request says which
 *       entry to add, so a new route is never open by accident.
 *   <li>A {@code public} entry (or an {@code unreviewed} one) lets anyone through.
 *   <li>Otherwise the caller must be signed in and reach the entry's level, or hold one of its {@code grants}.
 * </ol>
 *
 * <p>A refusal here is just "no": Spring's exception handling turns it into 401 when nobody is signed in and 403
 * when someone is, with the JSON answers the API already used. Rules about one record ("only the creator may edit")
 * stay in the controller, and a method's own {@code @PreAuthorize} still applies on top of this check.
 */
public final class PermissionAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    /** Request attribute that holds what to tell a refused caller when the cause is a missing entry. */
    public static final String REFUSAL = PermissionAuthorizationManager.class.getName() + ".REFUSAL";

    private static final AuthorizationDecision GRANTED = new AuthorizationDecision(true);
    private static final AuthorizationDecision DENIED = new AuthorizationDecision(false);

    private final PermissionPolicy policy;
    private final AuthenticationTrustResolver trust = new AuthenticationTrustResolverImpl();

    public PermissionAuthorizationManager(PermissionPolicy policy) {
        this.policy = policy;
    }

    public PermissionPolicy policy() {
        return policy;
    }

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        HttpServletRequest request = context.getRequest();
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        if (method.equals("OPTIONS")) {
            return GRANTED;
        }
        String lookup = method.equals("HEAD") ? "GET" : method;
        PathContainer path = ServletRequestPathUtils.parseAndCache(request).pathWithinApplication();

        Optional<PermissionPolicy.Entry> found = policy.find(lookup, path);
        if (found.isEmpty()) {
            request.setAttribute(REFUSAL, PermissionPolicy.unlistedMessage(method, path.value()));
            return DENIED;
        }
        PermissionPolicy.Entry entry = found.get();
        if (entry.level() == AccessLevel.PUBLIC) {
            return GRANTED;
        }
        Authentication caller = authentication.get();
        if (caller == null || trust.isAnonymous(caller) || !caller.isAuthenticated()) {
            return DENIED;
        }
        if (AccessLevel.ofAuthorities(caller.getAuthorities()).reaches(entry.level())) {
            return GRANTED;
        }
        boolean granted = caller.getAuthorities().stream().anyMatch(a -> entry.grants().contains(a.getAuthority()));
        return granted ? GRANTED : DENIED;
    }
}

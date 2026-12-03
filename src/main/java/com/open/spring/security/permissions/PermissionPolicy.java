package com.open.spring.security.permissions;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import org.springframework.web.util.pattern.PatternParseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Who may make each request, read from {@code permissions.json}: the one place that says so.
 *
 * <p>The file has one flat list per level, and each entry is {@code METHOD /route}, with the route written
 * the way the controller maps it ({@code /api/person/{id}}):
 *
 * <pre>
 * {
 *   "public":     ["POST /authenticate", "GET /api/kit"],
 *   "member":     ["GET /api/jokes/**"],
 *   "staff":      ["POST /api/quests/**"],
 *   "admin":      ["DELETE /api/person/**"],
 *   "unreviewed": ["GET /api/make/**"],
 *   "pinned":     ["POST /authenticate"],
 *   "grants":     {"POST /api/assignments/auto-create": ["ROLE_ASSIGNMENT_SYNC"]}
 * }
 * </pre>
 *
 * <ul>
 *   <li>{@code public}: anyone, signed in or not, on purpose. {@code member}: any signed-in account.
 *       {@code staff}: staff and admin. {@code admin}: admin only. Levels add up.
 *   <li>{@code unreviewed}: open to anyone, because it always was and nobody has decided it should not be.
 *       It is a to-do list: move each entry to the level it belongs at.
 *   <li>{@code pinned}: requests nobody may change from the website (sign-in and the pages that manage permissions),
 *       so no one can lock everyone out.
 *   <li>{@code grants}: authorities that may make one request whatever their level, such as the service account
 *       that syncs assignments.
 *   <li>A request that is in no list is closed: it is refused for everyone, and the answer names the entry to add.
 *   <li>A route may use {@code *} as its method for "any method".
 * </ul>
 *
 * <p>When several entries match a request, the most specific route wins (as in Spring MVC): a literal route beats
 * one with a {@code {variable}}, which beats a {@code **}, and an exact method beats {@code *}.
 */
public final class PermissionPolicy {

    public static final String FILE = "permissions.json";
    public static final String UNREVIEWED = "unreviewed";

    private static final List<String> LEVEL_LISTS = List.of("public", "member", "staff", "admin");
    private static final Set<String> KEYS = new LinkedHashSet<>(
            List.of("public", "member", "staff", "admin", UNREVIEWED, "pinned", "grants"));
    private static final Pattern REQUEST = Pattern.compile("^(GET|POST|PUT|PATCH|DELETE|\\*) (/\\S*)$");
    private static final Pattern AUTHORITY = Pattern.compile("^ROLE_[A-Z0-9_]+$");

    /** One line of the file. {@code level} is PUBLIC for both {@code public} and {@code unreviewed} entries. */
    public record Entry(String method, String pattern, PathPattern compiled, AccessLevel level, boolean unreviewed,
            boolean pinned, Set<String> grants) {

        /** The entry as it is written in the file, {@code METHOD /route}. */
        public String request() {
            return method + " " + pattern;
        }
    }

    private final List<Entry> entries;

    private PermissionPolicy(List<Entry> entries) {
        this.entries = Collections.unmodifiableList(entries);
    }

    /** The policy shipped in the jar. Throws, naming every problem, when the file is not usable. */
    public static PermissionPolicy load() {
        try (InputStream in = new ClassPathResource(FILE).getInputStream()) {
            return parse(in, FILE);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + FILE + " from the classpath: " + e.getMessage(), e);
        }
    }

    public static PermissionPolicy parse(String json) {
        try {
            return parse(new ObjectMapper().readTree(json), "permissions");
        } catch (IOException e) {
            throw new IllegalArgumentException("permissions is not valid JSON: " + e.getMessage(), e);
        }
    }

    public static PermissionPolicy parse(InputStream in, String source) {
        try {
            return parse(new ObjectMapper().readTree(in), source);
        } catch (IOException e) {
            throw new IllegalArgumentException(source + " is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static PermissionPolicy parse(JsonNode root, String source) {
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(source + " must be a JSON object with one list per level");
        }
        List<String> problems = new ArrayList<>();
        root.fieldNames().forEachRemaining(key -> {
            if (!KEYS.contains(key)) {
                problems.add("unknown key \"" + key + "\" (the keys are " + String.join(", ", KEYS) + ")");
            }
        });

        PathPatternParser parser = newParser();
        Set<String> pinned = new LinkedHashSet<>(readList(root, "pinned", problems));
        Map<String, String> listOf = new LinkedHashMap<>();
        Map<String, Entry> byRequest = new LinkedHashMap<>();
        List<String> lists = new ArrayList<>(LEVEL_LISTS);
        lists.add(UNREVIEWED);

        Map<String, Set<String>> grants = readGrants(root, problems);
        for (String list : lists) {
            for (String request : readList(root, list, problems)) {
                Matcher m = REQUEST.matcher(request);
                if (!m.matches()) {
                    problems.add(list + ": \"" + request + "\" is not written METHOD /route (METHOD is GET, POST, PUT, PATCH, DELETE or *)");
                    continue;
                }
                String method = m.group(1);
                String pattern = m.group(2);
                PathPattern compiled;
                try {
                    compiled = parser.parse(pattern);
                } catch (PatternParseException e) {
                    problems.add(list + ": \"" + request + "\" has a route Spring cannot read (" + e.getMessage() + ")");
                    continue;
                }
                String key = method + " " + pattern;
                if (byRequest.containsKey(key)) {
                    problems.add("\"" + key + "\" is listed twice (in " + listOf.get(key) + " and in " + list + ")");
                    continue;
                }
                boolean unreviewed = list.equals(UNREVIEWED);
                AccessLevel level = unreviewed ? AccessLevel.PUBLIC : AccessLevel.fromId(list);
                listOf.put(key, list);
                byRequest.put(key, new Entry(method, pattern, compiled, level, unreviewed, pinned.contains(key),
                        grants.getOrDefault(key, Set.of())));
            }
        }
        for (String key : pinned) {
            if (!byRequest.containsKey(key)) {
                problems.add("pinned: \"" + key + "\" is not listed at any level");
            }
        }
        for (String key : grants.keySet()) {
            if (!byRequest.containsKey(key)) {
                problems.add("grants: \"" + key + "\" is not listed at any level");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(source + " has problems:\n  - " + String.join("\n  - ", problems));
        }
        return new PermissionPolicy(new ArrayList<>(byRequest.values()));
    }

    private static List<String> readList(JsonNode root, String name, List<String> problems) {
        JsonNode node = root.get(name);
        List<String> values = new ArrayList<>();
        if (node == null || node.isNull()) {
            return values;
        }
        if (!node.isArray()) {
            problems.add(name + " must be a list of \"METHOD /route\" strings");
            return values;
        }
        for (JsonNode item : node) {
            if (item.isTextual()) {
                values.add(item.asText());
            } else {
                problems.add(name + " has an entry that is not a string: " + item);
            }
        }
        return values;
    }

    private static Map<String, Set<String>> readGrants(JsonNode root, List<String> problems) {
        Map<String, Set<String>> grants = new LinkedHashMap<>();
        JsonNode node = root.get("grants");
        if (node == null || node.isNull()) {
            return grants;
        }
        if (!node.isObject()) {
            problems.add("grants must be an object: {\"METHOD /route\": [\"ROLE_X\"]}");
            return grants;
        }
        node.fields().forEachRemaining(field -> {
            Set<String> authorities = new LinkedHashSet<>();
            if (!field.getValue().isArray()) {
                problems.add("grants: \"" + field.getKey() + "\" must be a list of authorities");
            } else {
                for (JsonNode item : field.getValue()) {
                    if (item.isTextual() && AUTHORITY.matcher(item.asText()).matches()) {
                        authorities.add(item.asText());
                    } else {
                        problems.add("grants: \"" + field.getKey() + "\" has \"" + item.asText() + "\", which is not an authority like ROLE_NAME");
                    }
                }
            }
            grants.put(field.getKey(), authorities);
        });
        return grants;
    }

    /** The same pattern rules Spring MVC uses to route a request: a trailing slash is a different route. */
    static PathPatternParser newParser() {
        PathPatternParser parser = new PathPatternParser();
        parser.setMatchOptionalTrailingSeparator(false);
        return parser;
    }

    public List<Entry> entries() {
        return entries;
    }

    /** The entry written exactly {@code METHOD pattern}, if the file has one. */
    public Optional<Entry> exact(String method, String pattern) {
        return entries.stream().filter(e -> e.method().equals(method) && e.pattern().equals(pattern)).findFirst();
    }

    /** The most specific entry that covers this request, or empty when the request is in no list (so it is closed). */
    public Optional<Entry> find(String method, PathContainer path) {
        Entry best = null;
        for (Entry entry : entries) {
            if (!entry.method().equals(method) && !entry.method().equals("*")) {
                continue;
            }
            if (!entry.compiled().matches(path)) {
                continue;
            }
            if (best == null || moreSpecific(entry, best)) {
                best = entry;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<Entry> find(String method, String path) {
        return find(method, PathContainer.parsePath(path));
    }

    private static boolean moreSpecific(Entry a, Entry b) {
        int byRoute = PathPattern.SPECIFICITY_COMPARATOR.compare(a.compiled(), b.compiled());
        if (byRoute != 0) {
            return byRoute < 0;
        }
        return !a.method().equals("*") && b.method().equals("*");
    }

    /** What a refused caller is told when the request is in no list. */
    public static String unlistedMessage(String method, String path) {
        return "No permission is listed for " + method + " " + path + ". Add \"" + method + " " + path
                + "\" (written as the controller maps it) to " + FILE + " at the level it belongs.";
    }
}

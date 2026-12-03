package com.open.spring.mvc.resume;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.PersonJpaRepository;
import com.open.spring.system.ApiProblem;
import com.open.spring.system.TableSupport;

/**
 * Every member keeps one resume and anyone signed in can read it. Same fields, limits and rules as the Flask
 * backend (api/resume_api.py): headline, summary, location, skills (words), experience (role, company, start, end,
 * details), education (school, degree, start, end) and links (label, https:// address).
 */
@Service
public class MemberResumeService {

    static final Map<String, Integer> LIMITS = ordered("headline", 120, "summary", 1500, "location", 80);
    static final Map<String, Integer> MAX_ITEMS = Map.of("skills", 30, "experience", 20, "education", 10, "links", 8);
    static final Map<String, Map<String, Integer>> ENTRY_FIELDS = new LinkedHashMap<>();
    static {
        ENTRY_FIELDS.put("experience", ordered("role", 100, "company", 100, "start", 20, "end", 20, "details", 600));
        ENTRY_FIELDS.put("education", ordered("school", 100, "degree", 100, "start", 20, "end", 20));
        ENTRY_FIELDS.put("links", ordered("label", 40, "url", 300));
    }
    static final Map<String, List<String>> REQUIRED = Map.of(
            "experience", List.of("role"), "education", List.of("school"), "links", List.of("label", "url"));
    static final int SKILL_MAX = 40;

    private final MemberResumeRepository resumes;
    private final PersonJpaRepository people;
    private final JdbcTemplate jdbc;
    private volatile boolean tableChecked;

    public MemberResumeService(MemberResumeRepository resumes, PersonJpaRepository people, JdbcTemplate jdbc) {
        this.resumes = resumes;
        this.people = people;
        this.jdbc = jdbc;
    }

    /** My resume, or the same shape with nothing filled in when I have not written one. */
    public Map<String, Object> mine(Person me) {
        ensureTable();
        return resumes.findByPersonId(me.getId()).map(r -> read(r, me)).orElseGet(() -> empty(me));
    }

    /** Saves the whole document and returns it. */
    @Transactional
    public Map<String, Object> save(Object body, Person me) {
        ensureTable();
        Map<String, Object> fields = clean(body);
        MemberResume resume = resumes.findByPersonId(me.getId()).orElseGet(() -> new MemberResume(me.getId()));
        resume.setHeadline((String) fields.get("headline"));
        resume.setSummary((String) fields.get("summary"));
        resume.setLocation((String) fields.get("location"));
        resume.setSkills(cast(fields.get("skills")));
        resume.setExperience(cast(fields.get("experience")));
        resume.setEducation(cast(fields.get("education")));
        resume.setLinks(cast(fields.get("links")));
        resume.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        return read(resumes.save(resume), me);
    }

    @Transactional
    public void delete(Person me) {
        ensureTable();
        MemberResume resume = resumes.findByPersonId(me.getId())
                .orElseThrow(() -> ApiProblem.notFound("You have no resume to delete"));
        resumes.delete(resume);
    }

    /** Who has written a resume, with their headline, by name. */
    public List<Map<String, Object>> people() {
        ensureTable();
        List<MemberResume> rows = resumes.findWritten();
        Set<Long> ids = rows.stream().map(MemberResume::getPersonId).collect(Collectors.toSet());
        Map<Long, Person> owners = ids.isEmpty() ? Map.of()
                : people.findAllById(ids).stream().collect(Collectors.toMap(Person::getId, Function.identity()));
        return rows.stream()
                .filter(r -> owners.containsKey(r.getPersonId()))
                .sorted(Comparator.comparing((MemberResume r) -> String.valueOf(owners.get(r.getPersonId()).getName())))
                .map(r -> {
                    Person owner = owners.get(r.getPersonId());
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("uid", owner.getUid());
                    entry.put("name", owner.getName());
                    entry.put("headline", r.getHeadline());
                    entry.put("location", r.getLocation());
                    return entry;
                })
                .toList();
    }

    /** Someone's resume by uid; 404 when there is no such person or they have none. */
    public Map<String, Object> of(String uid) {
        ensureTable();
        Person owner = people.findByUid(uid);
        if (owner == null) {
            throw ApiProblem.notFound("No resume found");
        }
        return resumes.findByPersonId(owner.getId()).map(r -> read(r, owner))
                .orElseThrow(() -> ApiProblem.notFound("No resume found"));
    }

    static Map<String, Object> read(MemberResume r, Person owner) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("uid", owner.getUid());
        out.put("name", owner.getName());
        out.put("headline", r.getHeadline());
        out.put("summary", r.getSummary());
        out.put("location", r.getLocation());
        out.put("skills", r.getSkills() == null ? List.of() : r.getSkills());
        out.put("experience", r.getExperience() == null ? List.of() : r.getExperience());
        out.put("education", r.getEducation() == null ? List.of() : r.getEducation());
        out.put("links", r.getLinks() == null ? List.of() : r.getLinks());
        out.put("updated_at", r.getUpdatedAt() == null ? null : r.getUpdatedAt().toString());
        return out;
    }

    static Map<String, Object> empty(Person owner) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("uid", owner.getUid());
        out.put("name", owner.getName());
        out.put("headline", "");
        out.put("summary", "");
        out.put("location", "");
        out.put("skills", List.of());
        out.put("experience", List.of());
        out.put("education", List.of());
        out.put("links", List.of());
        out.put("updated_at", null);
        return out;
    }

    /**
     * Checks a whole resume. Unknown keys are ignored and missing ones become empty; an entry with every field
     * empty (a blank row from the form) is dropped. Throws ApiProblem with a message for the user.
     */
    static Map<String, Object> clean(Object body) {
        if (!(body instanceof Map<?, ?> map)) {
            throw ApiProblem.badRequest("Request body must be a JSON object");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        LIMITS.forEach((key, limit) -> out.put(key, text(map.get(key), limit, key)));

        Object rawSkills = map.get("skills") == null ? List.of() : map.get("skills");
        if (!(rawSkills instanceof List<?> skills) || skills.size() > MAX_ITEMS.get("skills")) {
            throw ApiProblem.badRequest("skills must be a list of at most " + MAX_ITEMS.get("skills"));
        }
        List<String> cleanedSkills = new ArrayList<>();
        for (Object item : skills) {
            String value = text(item, SKILL_MAX, "a skill");
            boolean seen = cleanedSkills.stream().anyMatch(s -> s.toLowerCase(Locale.ROOT).equals(value.toLowerCase(Locale.ROOT)));
            if (!value.isEmpty() && !seen) {
                cleanedSkills.add(value);
            }
        }
        out.put("skills", cleanedSkills);

        ENTRY_FIELDS.forEach((key, fields) -> {
            Object raw = map.get(key) == null ? List.of() : map.get(key);
            if (!(raw instanceof List<?> items) || items.size() > MAX_ITEMS.get(key)) {
                throw ApiProblem.badRequest(key + " must be a list of at most " + MAX_ITEMS.get(key));
            }
            List<Map<String, String>> rows = new ArrayList<>();
            for (Object item : items) {
                if (!(item instanceof Map<?, ?> entry)) {
                    throw ApiProblem.badRequest("each entry in " + key + " must be an object");
                }
                Map<String, String> row = new LinkedHashMap<>();
                fields.forEach((name, limit) -> row.put(name, text(entry.get(name), limit, key + " " + name)));
                if (row.values().stream().allMatch(String::isEmpty)) {
                    continue;
                }
                if (REQUIRED.get(key).stream().anyMatch(name -> row.get(name).isEmpty())) {
                    throw ApiProblem.badRequest("each entry in " + key + " needs: " + String.join(", ", REQUIRED.get(key)));
                }
                if (key.equals("links") && !safeLink(row.get("url"))) {
                    throw ApiProblem.badRequest("a link must start with https:// or http://");
                }
                rows.add(row);
            }
            out.put(key, rows);
        });
        return out;
    }

    private static String text(Object value, int limit, String label) {
        if (value == null) {
            return "";
        }
        if (!(value instanceof String s)) {
            throw ApiProblem.badRequest(label + " must be text");
        }
        String stripped = s.strip();
        if (stripped.length() > limit) {
            throw ApiProblem.badRequest(label + " is at most " + limit + " characters");
        }
        return stripped;
    }

    static boolean safeLink(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        return (lower.startsWith("https://") || lower.startsWith("http://")) && !url.contains(" ");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> cast(Object list) {
        return new ArrayList<>((List<Object>) list);
    }

    private static Map<String, Integer> ordered(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    private void ensureTable() {
        if (!tableChecked) {
            TableSupport.createIfMissing(jdbc, "member_resumes", MemberResume.COLUMNS);
            tableChecked = true;
        }
    }
}

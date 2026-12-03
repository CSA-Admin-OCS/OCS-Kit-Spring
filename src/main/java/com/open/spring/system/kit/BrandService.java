package com.open.spring.system.kit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Reads and changes the site's brand. Every field reads as '' until an admin sets it, and the Business and Education
 * sites then show their own placeholder. Same fields, limits and rules as the Flask backend (model/brand_setting.py).
 */
@Service
public class BrandService {

    /** Every field, with the longest value accepted, in the order they are returned. */
    public static final Map<String, Integer> FIELDS;
    static {
        Map<String, Integer> fields = new LinkedHashMap<>();
        fields.put("name", 80);             // the organization's name
        fields.put("tagline", 160);         // the home page's headline
        fields.put("hero_text", 600);       // the home page's welcome text
        fields.put("logo_url", 500);        // https://... or a path on the site (/images/logo.png)
        fields.put("hero_image_url", 500);
        FIELDS = java.util.Collections.unmodifiableMap(fields);
    }
    private static final List<String> URL_FIELDS = List.of("logo_url", "hero_image_url");

    private final BrandSettingRepository repository;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();
    private volatile boolean tableChecked;

    public BrandService(BrandSettingRepository repository, JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    /** Every field, '' where not set. */
    public Map<String, String> read() {
        ensureTable();
        Map<String, Object> stored = repository.findById(BrandSetting.ROW_ID)
                .map(row -> parse(row.getBrand()))
                .orElse(Map.of());
        Map<String, String> brand = new LinkedHashMap<>();
        for (String key : FIELDS.keySet()) {
            Object value = stored.get(key);
            brand.put(key, value == null ? "" : value.toString());
        }
        return brand;
    }

    /** Applies a PUT body: only the fields given change, '' clears one. Returns the whole brand. */
    @Transactional
    public Map<String, String> save(Object body, String actor) {
        Map<String, String> changes = validate(body);
        Map<String, String> current = read();
        current.putAll(changes);
        Map<String, String> stored = new LinkedHashMap<>();
        current.forEach((key, value) -> {
            if (!value.isEmpty()) {
                stored.put(key, value);
            }
        });
        String text = write(stored);
        Instant now = Instant.now();
        BrandSetting row = repository.findById(BrandSetting.ROW_ID).orElse(null);
        if (row == null) {
            row = new BrandSetting(text, actor, now);
        } else {
            row.update(text, actor, now);
        }
        repository.save(row);
        return read();
    }

    /** Back to unbranded. Returns the empty brand. */
    @Transactional
    public Map<String, String> clear() {
        ensureTable();
        if (repository.existsById(BrandSetting.ROW_ID)) {
            repository.deleteById(BrandSetting.ROW_ID);
        }
        return empty();
    }

    public static Map<String, String> empty() {
        Map<String, String> brand = new LinkedHashMap<>();
        FIELDS.keySet().forEach(key -> brand.put(key, ""));
        return brand;
    }

    /**
     * The changes in a PUT body, trimmed. Throws IllegalArgumentException with a message for the user when the body
     * is not an object, names an unknown field, has a value that is not text or is too long, or has a URL that is not
     * https://, http:// or a path on this site.
     */
    public static Map<String, String> validate(Object body) {
        if (!(body instanceof Map<?, ?> map) || map.isEmpty()) {
            throw new IllegalArgumentException("Send a JSON object with at least one of: " + String.join(", ", FIELDS.keySet()));
        }
        TreeSet<String> unknown = new TreeSet<>();
        map.keySet().forEach(key -> {
            if (!FIELDS.containsKey(String.valueOf(key))) {
                unknown.add(String.valueOf(key));
            }
        });
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Unknown field" + (unknown.size() > 1 ? "s" : "") + ": " + String.join(", ", unknown));
        }
        Map<String, String> changes = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (!(entry.getValue() instanceof String raw)) {
                throw new IllegalArgumentException(key + " must be text");
            }
            String value = raw.strip();
            int limit = FIELDS.get(key);
            if (value.length() > limit) {
                throw new IllegalArgumentException(key + " is longer than " + limit + " characters");
            }
            if (!value.isEmpty() && URL_FIELDS.contains(key) && !urlOk(value)) {
                throw new IllegalArgumentException(key + " must start with https:// (or be a path starting with /) and have no spaces or quotes");
            }
            changes.put(key, value);
        }
        return changes;
    }

    /** https:// or http://, or a path on this site; never another scheme (javascript:, data:) and never markup. */
    static boolean urlOk(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        boolean startsOk = lower.startsWith("https://") || lower.startsWith("http://")
                || (value.startsWith("/") && !value.startsWith("//"));
        return startsOk && value.chars().noneMatch(ch -> " \t\r\n<>\"'`".indexOf(ch) >= 0);
    }

    private void ensureTable() {
        if (!tableChecked) {
            jdbc.execute("CREATE TABLE IF NOT EXISTS brand_setting ("
                    + "id INTEGER NOT NULL PRIMARY KEY, "
                    + "brand TEXT NOT NULL, "
                    + "updated_by VARCHAR(255), "
                    + "updated_at TIMESTAMP NOT NULL)");
            tableChecked = true;
        }
    }

    private Map<String, Object> parse(String text) {
        try {
            Map<String, Object> value = json.readValue(text, new TypeReference<Map<String, Object>>() { });
            return value == null ? Map.of() : value;
        } catch (JsonProcessingException e) {
            throw new KitStateUnavailableException("The stored brand cannot be read: " + e.getOriginalMessage());
        }
    }

    private String write(Map<String, String> brand) {
        try {
            return json.writeValueAsString(brand);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}

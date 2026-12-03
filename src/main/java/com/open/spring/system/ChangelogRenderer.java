package com.open.spring.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

/**
 * Turns CHANGELOG.md into the Changelog page, the same way the OCS-Kit-Flask backend does (api/changelog.py).
 *
 * A release is headed '## version · date · title' (the version is a tag such as v0.3.0, or Unreleased), then
 * 'Areas: ...', then one '### kind' per sort of change (Added, Changed, Fixed, Removed, Security, Known issues).
 * An item that may need action starts with '**Breaking:**'. A '## ' heading in any other form is a note.
 *
 * Only what the file uses is handled: those headings, one-level '- ' lists, one-line paragraphs, `code`, **bold**
 * and [links](https://...). All text is HTML-escaped first, so the page can show the result as HTML safely.
 */
public final class ChangelogRenderer {

    /** One release or note. bodyHtml is safe HTML. */
    public record Section(String id, String version, String date, String titleHtml, List<String> areas,
                          int breaking, String bodyHtml) { }

    /** The introduction (safe HTML), the sections in file order, and each day's first entry for the jump buttons. */
    public record Page(String introduction, List<Section> sections, Map<String, String> days) { }

    private static final Map<String, String> KINDS = Map.of("Added", "added", "Changed", "changed", "Fixed", "fixed",
            "Removed", "removed", "Security", "security", "Known issues", "known");
    private static final String BREAKING = "**Breaking:** ";
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    private static final Pattern BOLD = Pattern.compile("\\*\\*([^*]+)\\*\\*");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)");

    private ChangelogRenderer() {
    }

    public static Page render(String text) {
        List<String> introduction = new ArrayList<>();
        List<Builder> sections = new ArrayList<>();
        List<String> body = introduction;
        Builder section = null;
        boolean inList = false;
        for (String line : text.split("\\R", -1)) {
            boolean item = line.startsWith("- ");
            if (inList && !item) {
                if (!line.isBlank()) {
                    body.add("</ul>");
                    inList = false;
                } else {
                    continue; // a blank line does not end a list
                }
            }
            if (line.startsWith("## ")) {
                section = new Builder(line.substring(3));
                sections.add(section);
                body = section.body;
            } else if (line.startsWith("### ")) {
                String kind = line.substring(4);
                body.add("<h3><span class=\"cl-tag cl-" + KINDS.getOrDefault(kind, "other") + "\">" + inline(kind) + "</span></h3>");
            } else if (line.startsWith("Areas: ") && section != null) {
                section.areas = Arrays.stream(line.substring(7).split(",")).map(String::strip).toList();
            } else if (item) {
                if (!inList) {
                    body.add("<ul>");
                    inList = true;
                }
                String words = line.substring(2);
                String flag = "";
                if (words.startsWith(BREAKING)) {
                    words = words.substring(BREAKING.length());
                    flag = "<span class=\"cl-tag cl-breaking\">Breaking</span> ";
                    if (section != null) {
                        section.breaking++;
                    }
                }
                body.add("<li>" + flag + inline(words) + "</li>");
            } else if (!line.isBlank() && !line.startsWith("# ")) { // the file's title: the page has its own
                body.add("<p>" + inline(line) + "</p>");
            }
        }
        if (inList) {
            body.add("</ul>");
        }
        List<Section> built = sections.stream().map(Builder::build).toList();
        Map<String, String> days = new LinkedHashMap<>();
        built.stream().filter(s -> s.date() != null)
                .sorted((a, b) -> b.date().compareTo(a.date()))
                .forEach(s -> days.putIfAbsent(s.date(), s.id()));
        return new Page(String.join("\n", introduction), built, days);
    }

    /** Escapes the text, then turns `code`, **bold** and [label](https://...) into HTML. */
    static String inline(String text) {
        String html = HtmlUtils.htmlEscape(text, "UTF-8");
        html = CODE.matcher(html).replaceAll("<code>$1</code>");
        html = BOLD.matcher(html).replaceAll("<strong>$1</strong>");
        Matcher link = LINK.matcher(html);
        StringBuilder out = new StringBuilder();
        while (link.find()) {
            String label = link.group(1);
            String target = link.group(2);
            boolean web = target.startsWith("https://") || target.startsWith("http://");
            // a file that is not on the site (README.md) shows as its name only
            link.appendReplacement(out, Matcher.quoteReplacement(web ? "<a href=\"" + target + "\">" + label + "</a>" : label));
        }
        link.appendTail(out);
        return out.toString();
    }

    private static final class Builder {
        final String version;
        final String date;
        final String title;
        final String id;
        final List<String> body = new ArrayList<>();
        List<String> areas = List.of();
        int breaking;

        Builder(String heading) {
            String[] parts = heading.split(" · ");
            boolean release = parts.length == 3;
            version = release ? parts[0] : null;
            date = release ? parts[1] : null;
            title = release ? parts[2] : heading;
            // the date and the title: a day can have several entries, and a link keeps working when another is added
            id = ((date == null ? "" : date) + " " + title).toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        }

        Section build() {
            return new Section(id, version, date, inline(title), areas, breaking, String.join("\n", body));
        }
    }
}

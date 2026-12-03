package com.open.spring.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/** The Changelog page's renderer: the same rules as the Flask backend's api/changelog.py. */
class ChangelogRendererTest {

    @Test
    void readsReleasesNotesAndKinds() {
        ChangelogRenderer.Page page = ChangelogRenderer.render(String.join("\n",
                "# Changelog",
                "Intro with `code`.",
                "## Upgrading",
                "Read this first.",
                "## v1.0.0 · 2026-12-01 · First",
                "Areas: API, Database",
                "### Added",
                "- One",
                "",
                "- **Breaking:** Two",
                "### Odd kind",
                "Done."));
        assertEquals("<p>Intro with <code>code</code>.</p>", page.introduction());
        List<ChangelogRenderer.Section> sections = page.sections();
        assertEquals(2, sections.size());
        assertNull(sections.get(0).date());
        assertEquals("upgrading", sections.get(0).id());
        ChangelogRenderer.Section release = sections.get(1);
        assertEquals("v1.0.0", release.version());
        assertEquals("2026-12-01", release.date());
        assertEquals("2026-12-01-first", release.id());
        assertEquals(List.of("API", "Database"), release.areas());
        assertEquals(1, release.breaking());
        assertTrue(release.bodyHtml().contains("<span class=\"cl-tag cl-added\">Added</span>"));
        assertTrue(release.bodyHtml().contains("<ul>\n<li>One</li>\n<li><span class=\"cl-tag cl-breaking\">Breaking</span> Two</li>\n</ul>"));
        assertTrue(release.bodyHtml().contains("cl-other"));
        assertEquals("2026-12-01-first", page.days().get("2026-12-01"));
    }

    @Test
    void escapesEverythingAndLinksOnlyToTheWeb() {
        String html = ChangelogRenderer.inline("<script>x</script> **bold** [site](https://example.org) [readme](README.md) [bad](javascript:alert(1))");
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("<strong>bold</strong>"));
        assertTrue(html.contains("<a href=\"https://example.org\">site</a>"));
        assertTrue(html.contains(" readme "));
        assertFalse(html.contains("javascript:"));
    }

    @Test
    void theShippedChangelogLeavesNoMarkdownShowing() throws IOException {
        String text;
        try (InputStream in = new ClassPathResource("CHANGELOG.md").getInputStream()) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        ChangelogRenderer.Page page = ChangelogRenderer.render(text);
        assertFalse(page.sections().isEmpty());
        for (ChangelogRenderer.Section section : page.sections()) {
            String visible = section.bodyHtml().replaceAll("<[^>]+>", "");
            assertFalse(visible.contains("**"), section.id());
            assertFalse(visible.contains("`"), section.id());
            assertFalse(visible.contains("]("), section.id());
        }
    }
}

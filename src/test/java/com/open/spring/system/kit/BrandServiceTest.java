package com.open.spring.system.kit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The brand's PUT rules, the same as the Flask backend's model/brand_setting.py. */
class BrandServiceTest {

    @Test
    void emptyHasEveryFieldInOrder() {
        assertEquals(List.of("name", "tagline", "hero_text", "logo_url", "hero_image_url"),
                List.copyOf(BrandService.empty().keySet()));
        assertTrue(BrandService.empty().values().stream().allMatch(String::isEmpty));
    }

    @Test
    void trimsAndKeepsOnlyGivenFields() {
        assertEquals(Map.of("name", "Acme", "logo_url", ""),
                BrandService.validate(Map.of("name", "  Acme ", "logo_url", "")));
    }

    @Test
    void rejectsBadBodies() {
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(null));
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(List.of("name")));
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                () -> BrandService.validate(Map.of("colour", "red")));
        assertEquals("Unknown field: colour", unknown.getMessage());
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(Map.of("name", 5)));
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(Map.of("name", "x".repeat(81))));
    }

    @Test
    void urlsMustBeWebOrSitePaths() {
        assertTrue(BrandService.urlOk("https://example.org/logo.png"));
        assertTrue(BrandService.urlOk("/images/logo.png"));
        assertFalse(BrandService.urlOk("//evil.example/logo.png"));
        assertFalse(BrandService.urlOk("javascript:alert(1)"));
        assertFalse(BrandService.urlOk("https://example.org/a b.png"));
        assertFalse(BrandService.urlOk("https://example.org/\"onerror"));
        assertThrows(IllegalArgumentException.class, () -> BrandService.validate(Map.of("logo_url", "data:image/png;base64,AAA")));
    }
}

package com.open.spring.system.kit;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The site's brand, which the Business and Education sites show on their home page and navigation.
 *
 * GET    /api/kit/brand        public: name, tagline, hero_text, logo_url, hero_image_url ('' where not set)
 * PUT    /api/kit/admin/brand  admin: sets any of those fields ('' clears one); returns the brand
 * DELETE /api/kit/admin/brand  admin: back to unbranded; returns the empty brand
 *
 * Same contract as the Flask backend's api/kit_api.py, so a Pages site can use either backend.
 */
@RestController
public class BrandApiController {

    private final BrandService brand;

    public BrandApiController(BrandService brand) {
        this.brand = brand;
    }

    @GetMapping("/api/kit/brand")
    public Map<String, String> read() {
        return brand.read();
    }

    @PutMapping("/api/kit/admin/brand")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Map<String, String> save(@RequestBody(required = false) Object body, Principal principal) {
        return brand.save(body, principal.getName());
    }

    @DeleteMapping("/api/kit/admin/brand")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Map<String, String> clear() {
        return brand.clear();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message", "The request body must be valid JSON"));
    }

    @ExceptionHandler(KitStateUnavailableException.class)
    public ResponseEntity<Map<String, String>> unavailable(KitStateUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", e.getMessage()));
    }
}

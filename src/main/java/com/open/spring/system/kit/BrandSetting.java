package com.open.spring.system.kit;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The site's brand, set by an admin: the organization's name, tagline, welcome text, logo and hero image, stored as
 * one JSON object. The table holds at most one row ({@link #ROW_ID}). See {@link BrandService}.
 */
@Entity
@Table(name = "brand_setting")
public class BrandSetting {

    public static final int ROW_ID = 1;

    @Id
    @Column(name = "id", nullable = false)
    private Integer id;

    /** JSON object with only the fields that are set. */
    @Column(name = "brand", nullable = false, columnDefinition = "TEXT")
    private String brand;

    /** uid of the admin who last changed it. */
    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BrandSetting() {
    }

    public BrandSetting(String brand, String updatedBy, Instant updatedAt) {
        this.id = ROW_ID;
        this.brand = brand;
        this.updatedBy = updatedBy;
        this.updatedAt = updatedAt;
    }

    public Integer getId() {
        return id;
    }

    public String getBrand() {
        return brand;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(String brand, String updatedBy, Instant updatedAt) {
        this.brand = brand;
        this.updatedBy = updatedBy;
        this.updatedAt = updatedAt;
    }
}

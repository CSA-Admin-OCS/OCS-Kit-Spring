package com.open.spring.mvc.resume;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A member's resume for the Resume pages of the Business and Education sites: one per person, readable by everyone
 * signed in. Same fields as the Flask backend's model/resume.py. MemberResumeApiController checks every field and
 * its length before saving, so what is stored is always plain text of a known size.
 *
 * Separate from {@link Resume} (the older /api/resume/me endpoint, keyed by username) because the shapes differ.
 * person_id is the Person's id with no foreign key, so deleting a person never fails because of their resume.
 */
@Entity
@Table(name = "member_resumes")
public class MemberResume {

    /** Columns for TableSupport.createIfMissing; must match the fields below. */
    static final String COLUMNS = "person_id BIGINT NOT NULL UNIQUE, "
            + "headline VARCHAR(120) NOT NULL, "
            + "summary TEXT NOT NULL, "
            + "location VARCHAR(80) NOT NULL, "
            + "skills TEXT NOT NULL, "
            + "experience TEXT NOT NULL, "
            + "education TEXT NOT NULL, "
            + "links TEXT NOT NULL, "
            + "updated_at TIMESTAMP NOT NULL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "person_id", nullable = false, unique = true)
    private Long personId;

    @Column(name = "headline", length = 120, nullable = false)
    private String headline = "";

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary = "";

    @Column(name = "location", length = 80, nullable = false)
    private String location = "";

    @Convert(converter = JsonListConverter.class)
    @Column(name = "skills", nullable = false, columnDefinition = "TEXT")
    private List<Object> skills = new ArrayList<>();

    @Convert(converter = JsonListConverter.class)
    @Column(name = "experience", nullable = false, columnDefinition = "TEXT")
    private List<Object> experience = new ArrayList<>();

    @Convert(converter = JsonListConverter.class)
    @Column(name = "education", nullable = false, columnDefinition = "TEXT")
    private List<Object> education = new ArrayList<>();

    @Convert(converter = JsonListConverter.class)
    @Column(name = "links", nullable = false, columnDefinition = "TEXT")
    private List<Object> links = new ArrayList<>();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected MemberResume() {
    }

    public MemberResume(Long personId) {
        this.personId = personId;
    }

    public Long getId() { return id; }
    public Long getPersonId() { return personId; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public List<Object> getSkills() { return skills; }
    public void setSkills(List<Object> skills) { this.skills = skills; }
    public List<Object> getExperience() { return experience; }
    public void setExperience(List<Object> experience) { this.experience = experience; }
    public List<Object> getEducation() { return education; }
    public void setEducation(List<Object> education) { this.education = education; }
    public List<Object> getLinks() { return links; }
    public void setLinks(List<Object> links) { this.links = links; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}

package com.open.spring.mvc.resume;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MemberResumeRepository extends JpaRepository<MemberResume, Long> {

    Optional<MemberResume> findByPersonId(Long personId);

    /** Resumes with something written in them (a headline or a summary). */
    @Query("SELECT r FROM MemberResume r WHERE r.headline <> '' OR r.summary <> ''")
    List<MemberResume> findWritten();
}

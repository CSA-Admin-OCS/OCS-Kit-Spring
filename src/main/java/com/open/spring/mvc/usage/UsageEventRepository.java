package com.open.spring.mvc.usage;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UsageEventRepository extends JpaRepository<UsageEvent, Long> {

    boolean existsByPersonIdAndPathAndCreatedAtGreaterThanEqual(Long personId, String path, LocalDateTime since);

    List<UsageEvent> findByCreatedAtGreaterThanEqual(LocalDateTime since);
}

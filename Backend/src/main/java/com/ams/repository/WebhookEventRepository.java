package com.ams.repository;

import com.ams.model.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {

    @Query("SELECT e FROM WebhookEvent e WHERE e.status IN ('pending','retry') " +
           "AND (e.nextAttemptAt IS NULL OR e.nextAttemptAt <= :now) " +
           "ORDER BY e.createdAt ASC LIMIT :limit")
    List<WebhookEvent> findPending(@Param("now") LocalDateTime now, @Param("limit") int limit);
}

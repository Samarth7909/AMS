package com.ams.repository;

import com.ams.model.Webhook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WebhookRepository extends JpaRepository<Webhook, Long> {

    List<Webhook> findAllByOrderByCreatedAtDesc();

    @Query("SELECT COUNT(w) FROM Webhook w WHERE w.status = 'active' AND (w.direction = 'outbound' OR w.direction = 'bidirectional')")
    long countActiveOutbound();

    @Query("SELECT w FROM Webhook w WHERE w.status = 'active' AND (w.direction = 'outbound' OR w.direction = 'bidirectional')")
    List<Webhook> findActiveOutbound();
}

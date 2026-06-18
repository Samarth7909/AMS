package com.ams.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "updates")
@Data
@NoArgsConstructor
public class AppUpdate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String version;

    @Column(nullable = false, length = 50)
    private String source;

    @Column(columnDefinition = "TEXT")
    private String manifest;

    @Column(nullable = false, length = 20)
    private String status = "installed";

    @Column(name = "installed_at")
    private LocalDateTime installedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (installedAt == null) installedAt = LocalDateTime.now();
    }
}

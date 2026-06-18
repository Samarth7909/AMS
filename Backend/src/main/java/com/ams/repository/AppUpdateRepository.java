package com.ams.repository;

import com.ams.model.AppUpdate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface AppUpdateRepository extends JpaRepository<AppUpdate, Long> {

    List<AppUpdate> findAllByOrderByInstalledAtDesc();

    @Query("SELECT u.version FROM AppUpdate u WHERE u.status = 'installed' ORDER BY u.installedAt DESC LIMIT 1")
    Optional<String> findLatestInstalledVersion();
}

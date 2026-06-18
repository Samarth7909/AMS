package com.ams.repository;

import com.ams.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByExternalId(String externalId);

    @Query("SELECT u FROM User u WHERE " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%',:q,'%')) OR " +
           "LOWER(u.email) LIKE LOWER(CONCAT('%',:q,'%')) OR " +
           "LOWER(u.personalEmail) LIKE LOWER(CONCAT('%',:q,'%')) OR " +
           "LOWER(u.employeeId) LIKE LOWER(CONCAT('%',:q,'%')) OR " +
           "LOWER(u.externalId) LIKE LOWER(CONCAT('%',:q,'%')) OR " +
           "LOWER(u.department) LIKE LOWER(CONCAT('%',:q,'%')) " +
           "ORDER BY u.createdAt DESC")
    List<User> search(@Param("q") String q);

    @Query("SELECT u FROM User u ORDER BY u.createdAt DESC")
    List<User> findAllOrderByCreatedAtDesc();
}

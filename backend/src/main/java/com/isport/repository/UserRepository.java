package com.isport.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import com.isport.dto.UserStatsResponse;
import com.isport.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(Long id);

    // Compter séparément évite de multiplier les événements créés par le nombre d'inscrits.
    @Query("""
        select new com.isport.dto.UserStatsResponse(
            (select count(e) from Event e where e.organizer.id = u.id),
            (select count(e) from Event e join e.participants p where p.id = u.id))
        from User u where u.id = :userId
        """)
    Optional<UserStatsResponse> findStatsById(Long userId);

    boolean existsByEmail(String email);

    boolean existsByLogin(String login);

    Optional<User> findByEmail(String email);
}

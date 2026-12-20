package com.isport.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.isport.dto.PublicEventResponse;
import com.isport.entity.Event;

public interface EventRepository extends JpaRepository<Event, Long> {

    boolean existsByIdAndParticipants_Id(Long id, Long userId);

    // Projection publique sans compte, liste de participants ni état personnel.
    @Query("""
        select new com.isport.dto.PublicEventResponse(
            e.title, e.sport, e.startsAt, e.place, e.maxParticipants - size(e.participants))
        from Event e
        where e.startsAt > :now and (:sportKey is null or e.sportKey = :sportKey)
        order by e.startsAt, e.id
        """)
    List<PublicEventResponse> publicPreview(
        @Param("now") LocalDateTime now, @Param("sportKey") String sportKey, Pageable limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);

    // Une seule requête SQL par appel :
    // - l'organisateur est lu par jointure
    // - le nombre de participants et « joined » sont des sous-requêtes sur event_participants
    //   (clé primaire event_id, user_id), au lieu de charger tous les participants
    String UPCOMING_SUMMARY = """
        select new com.isport.repository.EventSummary(
            e.id, e.title, e.sport, e.startsAt, e.place, e.maxParticipants,
            o.id, o.login,
            size(e.participants),
            case when exists (
                select 1 from Event e2 join e2.participants p
                where e2.id = e.id and p.id = :userId
            ) then true else false end)
        from Event e
        left join e.organizer o
        """;

    // Événements à venir, du plus proche au plus lointain (index idx_events_starts_at)
    @Query(UPCOMING_SUMMARY + " where e.startsAt >= :from order by e.startsAt asc, e.id asc")
    List<EventSummary> findUpcoming(@Param("from") LocalDateTime from, @Param("userId") Long userId);

    // Même chose, pour un seul sport (index idx_events_sport_key_starts_at)
    @Query(UPCOMING_SUMMARY + " where e.sportKey = :sportKey and e.startsAt >= :from order by e.startsAt asc, e.id asc")
    List<EventSummary> findUpcomingBySport(@Param("sportKey") String sportKey,
                                           @Param("from") LocalDateTime from,
                                           @Param("userId") Long userId);

    // US-20 : historique de l'utilisateur, passés et à venir, du plus ancien au plus récent.
    // Ce sont les événements qu'il organise ou auxquels il est inscrit
    // (index idx_events_organizer_id et idx_event_participants_user_id), en une seule requête SQL.
    @Query(UPCOMING_SUMMARY + """
         where o.id = :userId
            or exists (
                select 1 from Event e3 join e3.participants p3
                where e3.id = e.id and p3.id = :userId
            )
         order by e.startsAt asc, e.id asc
        """)
    List<EventSummary> findByOrganizerOrParticipant(@Param("userId") Long userId);

    // Remplit sport_key pour les événements créés avant l'ajout de cette colonne
    @Modifying
    @Query("update Event e set e.sportKey = lower(trim(e.sport)) where e.sportKey is null")
    int fillMissingSportKeys();
}

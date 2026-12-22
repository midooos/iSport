package com.isport.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.isport.dto.ParticipantResponse;
import com.isport.dto.PublicEventResponse;
import com.isport.entity.Event;

public interface EventRepository extends JpaRepository<Event, Long> {

    @EntityGraph(attributePaths = {"organizer", "participants"})
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findDetailById(@Param("id") Long id);

    boolean existsByIdAndParticipants_Id(Long id, Long userId);

    @Query("""
        select new com.isport.dto.ParticipantResponse(u.id, u.login)
        from Event e join e.participants u
        where e.id = :eventId
        order by u.login asc
        """)
    List<ParticipantResponse> findParticipants(@Param("eventId") Long eventId);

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

    // Événements à venir, du plus proche au plus lointain.
    // La date utilise l'index starts_at ; le sport utilise sport_key + starts_at.
    // Une recherche de lieu vide est ignorée et une recherche renseignée est insensible à la casse.
    @Query(UPCOMING_SUMMARY + """
         where e.startsAt >= :from
           and (:sportKey is null or e.sportKey = :sportKey)
         order by e.startsAt asc, e.id asc
        """)
    List<EventSummary> findUpcoming(
        @Param("from") LocalDateTime from,
        @Param("sportKey") String sportKey,
        @Param("userId") Long userId);

    @Query(UPCOMING_SUMMARY + """
         where e.startsAt >= :from
           and (:sportKey is null or e.sportKey = :sportKey)
           and lower(e.place) like lower(:location)
         order by e.startsAt asc, e.id asc
        """)
    List<EventSummary> findUpcomingByLocation(
        @Param("from") LocalDateTime from,
        @Param("sportKey") String sportKey,
        @Param("location") String location,
        @Param("userId") Long userId);

    @Query(UPCOMING_SUMMARY + """
         where e.startsAt >= :from
           and e.startsAt < :to
           and (:sportKey is null or e.sportKey = :sportKey)
         order by e.startsAt asc, e.id asc
        """)
    List<EventSummary> findUpcomingByDate(
        @Param("from") LocalDateTime from,
        @Param("to") LocalDateTime to,
        @Param("sportKey") String sportKey,
        @Param("userId") Long userId);

    @Query(UPCOMING_SUMMARY + """
         where e.startsAt >= :from
           and e.startsAt < :to
           and (:sportKey is null or e.sportKey = :sportKey)
           and lower(e.place) like lower(:location)
         order by e.startsAt asc, e.id asc
        """)
    List<EventSummary> findUpcomingByDateAndLocation(
        @Param("from") LocalDateTime from,
        @Param("to") LocalDateTime to,
        @Param("sportKey") String sportKey,
        @Param("location") String location,
        @Param("userId") Long userId);
    // Historique personnel : seules les inscriptions conservées sont renvoyées.
    @Query(UPCOMING_SUMMARY + """
        where exists (
            select 1 from Event e2 join e2.participants p
            where e2.id = e.id and p.id = :userId
        ) and e.startsAt < :now
        order by e.startsAt desc, e.id desc
        """)
    List<EventSummary> findHistory(@Param("now") LocalDateTime now,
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

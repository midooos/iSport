package com.isport.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.isport.entity.EventMessage;

public interface EventMessageRepository extends JpaRepository<EventMessage, Long> {

    // Messages d'un événement, du plus ancien au plus récent, avec leur auteur (une seule requête)
    @EntityGraph(attributePaths = "author")
    List<EventMessage> findByEventIdOrderByCreatedAtAscIdAsc(Long eventId);

    @Query(value = """
        select m.event_id as event_id, e.title as event_title, count(m.id) as unread_count
        from event_messages m
        join events e on e.id = m.event_id and e.cancelled_at is null
        left join event_message_reads r
          on r.event_id = m.event_id and r.user_id = :userId
        where m.author_id <> :userId
          and not exists (select 1 from community_hidden h where h.message_id=m.id)
          and not exists (select 1 from community_links l where l.state='blocked' and
            ((l.uid=:userId and l.target=m.author_id) or (l.target=:userId and l.uid=m.author_id)))
          and (
            r.last_read_at is null
            or m.created_at > r.last_read_at
            or (m.created_at = r.last_read_at
                and (r.last_read_message_id is null or m.id > r.last_read_message_id))
          )
          and (
            e.organizer_id = :userId
            or exists (
              select 1 from event_participants p
              where p.event_id = m.event_id and p.user_id = :userId
            )
          )
        group by m.event_id, e.title
        order by max(m.created_at) desc, m.event_id desc
        """, nativeQuery = true)
    List<UnreadCountProjection> countUnreadByUser(@Param("userId") Long userId);
}

package com.isport.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.isport.entity.EventMessageRead;

public interface EventMessageReadRepository extends JpaRepository<EventMessageRead, Long> {

    Optional<EventMessageRead> findByEvent_IdAndUser_Id(Long eventId, Long userId);

    @Modifying
    @Query(value = """
        merge into event_message_reads r
        using (values (:eventId, :userId, CAST(:lastReadAt AS timestamp), :lastReadMessageId))
          as incoming(event_id, user_id, last_read_at, last_read_message_id)
        on r.event_id = incoming.event_id and r.user_id = incoming.user_id
        when matched and (
            incoming.last_read_at > r.last_read_at
            or (incoming.last_read_at = r.last_read_at
                and (r.last_read_message_id is null
                     or incoming.last_read_message_id > r.last_read_message_id))
        ) then update set
            last_read_at = incoming.last_read_at,
            last_read_message_id = incoming.last_read_message_id
        when not matched then insert
            (event_id, user_id, last_read_at, last_read_message_id)
        values
            (incoming.event_id, incoming.user_id,
             incoming.last_read_at, incoming.last_read_message_id)
        """, nativeQuery = true)
    int markRead(@Param("eventId") Long eventId,
                 @Param("userId") Long userId,
                 @Param("lastReadAt") LocalDateTime lastReadAt,
                 @Param("lastReadMessageId") Long lastReadMessageId);

    @Modifying
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Query(value = """
        merge into event_message_reads r
        using (values (:eventId, :userId, CAST(:lastReadAt AS timestamp), :lastReadMessageId))
          as incoming(event_id, user_id, last_read_at, last_read_message_id)
        on r.event_id = incoming.event_id and r.user_id = incoming.user_id
        when matched and (
            incoming.last_read_at > r.last_read_at
            or (incoming.last_read_at = r.last_read_at
                and (r.last_read_message_id is null
                     or incoming.last_read_message_id > r.last_read_message_id))
        ) then update set
            last_read_at = incoming.last_read_at,
            last_read_message_id = incoming.last_read_message_id
        when not matched then insert
            (event_id, user_id, last_read_at, last_read_message_id)
        values
            (incoming.event_id, incoming.user_id,
             incoming.last_read_at, incoming.last_read_message_id)
        """, nativeQuery = true)
    int markReadRetry(@Param("eventId") Long eventId,
                      @Param("userId") Long userId,
                      @Param("lastReadAt") LocalDateTime lastReadAt,
                      @Param("lastReadMessageId") Long lastReadMessageId);
}

package com.isport.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.isport.entity.EventMessageRead;

public interface EventMessageReadRepository extends JpaRepository<EventMessageRead, Long> {

    @Modifying
    @Query(value = """
        merge into event_message_reads r
        using (values (:eventId, :userId, :lastReadAt))
          as incoming(event_id, user_id, last_read_at)
        on r.event_id = incoming.event_id and r.user_id = incoming.user_id
        when matched and incoming.last_read_at > r.last_read_at
          then update set last_read_at = incoming.last_read_at
        when not matched
          then insert (event_id, user_id, last_read_at)
          values (incoming.event_id, incoming.user_id, incoming.last_read_at)
        """, nativeQuery = true)
    int markRead(@Param("eventId") Long eventId,
                 @Param("userId") Long userId,
                 @Param("lastReadAt") LocalDateTime lastReadAt);
}

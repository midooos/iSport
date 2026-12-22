package com.isport.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.isport.entity.EventMessageRead;

public interface EventMessageReadRepository extends JpaRepository<EventMessageRead, Long> {

    Optional<EventMessageRead> findByEvent_IdAndUser_Id(Long eventId, Long userId);

    @Modifying
    @Query(value = """
        insert into event_message_reads(event_id, user_id, last_read_at, last_read_message_id)
        values (:eventId, :userId, CAST(:lastReadAt AS timestamp), :lastReadMessageId)
        on conflict (event_id, user_id) do update
        set last_read_at = case
            when excluded.last_read_at > event_message_reads.last_read_at
              or (excluded.last_read_at = event_message_reads.last_read_at
                  and (event_message_reads.last_read_message_id is null
                       or excluded.last_read_message_id > event_message_reads.last_read_message_id))
            then excluded.last_read_at
            else event_message_reads.last_read_at
        end,
        last_read_message_id = case
            when excluded.last_read_at > event_message_reads.last_read_at
              or (excluded.last_read_at = event_message_reads.last_read_at
                  and (event_message_reads.last_read_message_id is null
                       or excluded.last_read_message_id > event_message_reads.last_read_message_id))
            then excluded.last_read_message_id
            else event_message_reads.last_read_message_id
        end
        """, nativeQuery = true)
    int markRead(@Param("eventId") Long eventId,
                 @Param("userId") Long userId,
                 @Param("lastReadAt") LocalDateTime lastReadAt,
                 @Param("lastReadMessageId") Long lastReadMessageId);
}

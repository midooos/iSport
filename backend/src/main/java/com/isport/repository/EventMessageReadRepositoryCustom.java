package com.isport.repository;

import java.time.LocalDateTime;

public interface EventMessageReadRepositoryCustom {

    int markRead(Long eventId, Long userId,
                 LocalDateTime lastReadAt, Long lastReadMessageId);
}

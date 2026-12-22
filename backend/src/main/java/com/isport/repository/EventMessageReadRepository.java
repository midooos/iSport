package com.isport.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.isport.entity.EventMessageRead;

public interface EventMessageReadRepository
        extends JpaRepository<EventMessageRead, Long>, EventMessageReadRepositoryCustom {

    Optional<EventMessageRead> findByEvent_IdAndUser_Id(Long eventId, Long userId);
}

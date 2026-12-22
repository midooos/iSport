package com.isport.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.isport.entity.EventMessage;

public interface EventMessageRepository extends JpaRepository<EventMessage, Long> {

    // Messages d'un événement, du plus ancien au plus récent, avec leur auteur (une seule requête)
    @EntityGraph(attributePaths = "author")
    List<EventMessage> findByEventIdOrderByCreatedAtAscIdAsc(Long eventId);
}

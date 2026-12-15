package com.pulso.group;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainingGroupRepository extends JpaRepository<TrainingGroup, Long> {

    @EntityGraph(attributePaths = { "slots", "slots.gymClass", "members" })
    List<TrainingGroup> findAllByOrderByActiveDescStartDateDesc();

    @EntityGraph(attributePaths = { "slots", "slots.gymClass", "members" })
    java.util.Optional<TrainingGroup> findWithAllById(Long id);
}

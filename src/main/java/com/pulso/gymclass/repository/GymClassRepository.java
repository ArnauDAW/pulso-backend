package com.pulso.gymclass.repository;

import com.pulso.gymclass.entity.GymClass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GymClassRepository
        extends JpaRepository<GymClass, Long> {

    List<GymClass> findByActiveTrueOrderByNameAsc();

    Optional<GymClass> findByIdAndActiveTrue(Long id);
}

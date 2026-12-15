package com.pulso.recommendation;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SportProfileRepository extends JpaRepository<SportProfile, Long> {

    Optional<SportProfile> findByUser_Id(Long userId);
}

package com.pulso.schedule;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OpeningHoursRepository extends JpaRepository<OpeningHours, Long> {

    Optional<OpeningHours> findByDayOfWeek(int dayOfWeek);

    List<OpeningHours> findAllByOrderByDayOfWeekAsc();
}

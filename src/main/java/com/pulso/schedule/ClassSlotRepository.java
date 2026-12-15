package com.pulso.schedule;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassSlotRepository extends JpaRepository<ClassSlot, Long> {

    List<ClassSlot> findByActiveTrueOrderByDayOfWeekAscStartTimeAsc();

    List<ClassSlot> findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(int dayOfWeek);

    List<ClassSlot> findByGymClass_IdAndActiveTrue(Long classId);

    Optional<ClassSlot> findFirstByGymClass_IdAndDayOfWeekAndStartTimeAndActiveTrue(
            Long classId, int dayOfWeek, LocalTime startTime);
}

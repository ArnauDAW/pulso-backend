package com.pulso.schedule;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BlockedSlotRepository extends JpaRepository<BlockedSlot, Long> {

    @Query("SELECT b FROM BlockedSlot b WHERE b.startTime < :to AND b.endTime > :from ORDER BY b.startTime")
    List<BlockedSlot> findOverlapping(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    List<BlockedSlot> findByEndTimeGreaterThanOrderByStartTimeAsc(LocalDateTime from);
}

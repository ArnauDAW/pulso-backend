package com.pulso.schedule;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClosedPeriodRepository extends JpaRepository<ClosedPeriod, Long> {

    @Query("SELECT c FROM ClosedPeriod c WHERE c.startDate <= :date AND c.endDate >= :date")
    List<ClosedPeriod> findCovering(@Param("date") LocalDate date);

    List<ClosedPeriod> findByEndDateGreaterThanEqualOrderByStartDateAsc(LocalDate from);
}

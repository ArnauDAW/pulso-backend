package com.pulso.membership;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipFeeRepository extends JpaRepository<MembershipFee, Long> {

    @EntityGraph(attributePaths = "user")
    List<MembershipFee> findByPeriodBetweenOrderByPeriodAscPaidAtAsc(LocalDate from, LocalDate to);

    List<MembershipFee> findByUser_IdOrderByPeriodDesc(Long userId);

    Optional<MembershipFee> findByUser_IdAndPeriod(Long userId, LocalDate period);
}

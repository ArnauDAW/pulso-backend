package com.pulso.activity.repository;

import com.pulso.activity.entity.ActivityEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityEventRepository
        extends JpaRepository<ActivityEvent, Long> {

    List<ActivityEvent> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}

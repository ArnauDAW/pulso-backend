package com.pulso.finance.repository;

import com.pulso.finance.entity.RecurringExpense;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, Long> {

    List<RecurringExpense> findByActiveTrue();

    List<RecurringExpense> findAllByOrderByActiveDescConceptAsc();
}

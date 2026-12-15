package com.pulso.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.pulso.finance.entity.Expense;
import com.pulso.finance.entity.ExpenseCategory;
import com.pulso.finance.entity.RecurringExpense;
import com.pulso.finance.repository.ExpenseRepository;
import com.pulso.finance.repository.RecurringExpenseRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RecurringExpenseTests {

    private ExpenseRepository expenses;
    private RecurringExpenseService service;

    @BeforeEach
    void setUp() {
        expenses = mock(ExpenseRepository.class);
        service = new RecurringExpenseService(mock(RecurringExpenseRepository.class), expenses, Clock.systemUTC());
    }

    @Test
    void createsTheMonthsWhoseChargeDayHasArrived() {
        // Alquiler el día 5 desde septiembre; hoy es 10 de noviembre: septiembre, octubre y noviembre.
        RecurringExpense rent = recurring(5, LocalDate.of(2026, 9, 1));

        int created = service.generateDue(rent, LocalDate.of(2026, 11, 10));

        assertThat(created).isEqualTo(3);
        ArgumentCaptor<Expense> saved = ArgumentCaptor.forClass(Expense.class);
        verify(expenses, times(3)).save(saved.capture());
        List<LocalDate> dates = saved.getAllValues().stream().map(Expense::getExpenseDate).toList();
        assertThat(dates).containsExactly(
                LocalDate.of(2026, 9, 5), LocalDate.of(2026, 10, 5), LocalDate.of(2026, 11, 5));
        assertThat(saved.getValue().getCategory()).isEqualTo(ExpenseCategory.RENT);
        assertThat(rent.getLastGeneratedMonth()).isEqualTo(LocalDate.of(2026, 11, 1));
    }

    @Test
    void waitsUntilTheChargeDayOfTheCurrentMonth() {
        RecurringExpense internet = recurring(20, LocalDate.of(2026, 11, 1));

        assertThat(service.generateDue(internet, LocalDate.of(2026, 11, 10))).isZero();
        verify(expenses, never()).save(any());
        assertThat(service.nextChargeDate(internet, LocalDate.of(2026, 11, 10))).isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void doesNotRepeatMonthsAlreadyCreated() {
        RecurringExpense rent = recurring(5, LocalDate.of(2026, 9, 1));
        service.generateDue(rent, LocalDate.of(2026, 11, 10));

        assertThat(service.generateDue(rent, LocalDate.of(2026, 11, 30))).isZero();
        assertThat(service.generateDue(rent, LocalDate.of(2026, 12, 5))).isEqualTo(1);
    }

    @Test
    void usesTheLastDayInShorterMonths() {
        RecurringExpense fee = recurring(31, LocalDate.of(2027, 2, 1));

        service.generateDue(fee, LocalDate.of(2027, 2, 28));

        ArgumentCaptor<Expense> saved = ArgumentCaptor.forClass(Expense.class);
        verify(expenses).save(saved.capture());
        assertThat(saved.getValue().getExpenseDate()).isEqualTo(LocalDate.of(2027, 2, 28));
    }

    @Test
    void stopsAfterTheEndMonthAndWhenInactive() {
        RecurringExpense loan = recurring(1, LocalDate.of(2026, 9, 1));
        loan.setEndMonth(LocalDate.of(2026, 10, 1));
        assertThat(service.generateDue(loan, LocalDate.of(2026, 12, 15))).isEqualTo(2);

        RecurringExpense paused = recurring(1, LocalDate.of(2026, 9, 1));
        paused.setActive(false);
        assertThat(service.generateDue(paused, LocalDate.of(2026, 12, 15))).isZero();
    }

    private static RecurringExpense recurring(int day, LocalDate startMonth) {
        RecurringExpense recurring = new RecurringExpense();
        recurring.setConcept("Alquiler del local");
        recurring.setCategory(ExpenseCategory.RENT);
        recurring.setAmount(new BigDecimal("650.00"));
        recurring.setDayOfMonth(day);
        recurring.setStartMonth(startMonth);
        return recurring;
    }
}

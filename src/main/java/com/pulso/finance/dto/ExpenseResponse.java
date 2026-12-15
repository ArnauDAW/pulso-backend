package com.pulso.finance.dto;

import com.pulso.finance.entity.Expense;
import com.pulso.finance.entity.ExpenseCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ExpenseResponse(
        Long id,
        String concept,
        ExpenseCategory category,
        BigDecimal amount,
        LocalDate expenseDate,
        String notes,
        Long recurringExpenseId,
        LocalDateTime createdAt) {

    public static ExpenseResponse fromEntity(Expense expense) {
        return new ExpenseResponse(
                expense.getId(),
                expense.getConcept(),
                expense.getCategory(),
                expense.getAmount(),
                expense.getExpenseDate(),
                expense.getNotes(),
                expense.getRecurringExpenseId(),
                expense.getCreatedAt());
    }
}

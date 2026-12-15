package com.pulso.finance.dto;

import com.pulso.finance.entity.ExpenseCategory;
import com.pulso.finance.entity.RecurringExpense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

public record RecurringExpenseResponse(
        Long id,
        String concept,
        ExpenseCategory category,
        BigDecimal amount,
        int dayOfMonth,
        YearMonth startMonth,
        YearMonth endMonth,
        boolean active,
        String notes,
        LocalDate nextChargeDate) {

    public static RecurringExpenseResponse fromEntity(RecurringExpense recurring, LocalDate nextChargeDate) {
        return new RecurringExpenseResponse(
                recurring.getId(),
                recurring.getConcept(),
                recurring.getCategory(),
                recurring.getAmount(),
                recurring.getDayOfMonth(),
                YearMonth.from(recurring.getStartMonth()),
                recurring.getEndMonth() == null ? null : YearMonth.from(recurring.getEndMonth()),
                recurring.isActive(),
                recurring.getNotes(),
                nextChargeDate);
    }
}

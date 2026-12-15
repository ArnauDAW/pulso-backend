package com.pulso.finance.dto;

import com.pulso.finance.entity.ExpenseCategory;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.YearMonth;

public record RecurringExpenseRequest(
        @NotBlank(message = "Indica el concepto del gasto")
        @Size(max = 120, message = "El concepto no puede superar los 120 caracteres")
        String concept,

        @NotNull(message = "Selecciona una categoría")
        ExpenseCategory category,

        @NotNull(message = "Indica el importe")
        @DecimalMin(value = "0.01", message = "El importe debe ser mayor que 0")
        @DecimalMax(value = "99999999.99", message = "El importe es demasiado alto")
        @Digits(integer = 8, fraction = 2, message = "El importe admite como máximo 2 decimales")
        BigDecimal amount,

        @NotNull(message = "Indica el día del mes")
        @Min(value = 1, message = "El día debe estar entre 1 y 31")
        @Max(value = 31, message = "El día debe estar entre 1 y 31")
        Integer dayOfMonth,

        // Formato AAAA-MM. Si no se indica, desde el mes actual.
        YearMonth startMonth,

        // Formato AAAA-MM. Opcional.
        YearMonth endMonth,

        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres")
        String notes) {
}

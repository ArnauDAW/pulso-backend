package com.pulso.finance.dto;

import com.pulso.finance.entity.ExpenseCategory;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseRequest(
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

        @NotNull(message = "Indica la fecha del gasto")
        LocalDate expenseDate,

        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres")
        String notes) {
}

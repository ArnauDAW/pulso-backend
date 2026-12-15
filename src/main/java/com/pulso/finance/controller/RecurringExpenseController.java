package com.pulso.finance.controller;

import com.pulso.finance.dto.RecurringExpenseRequest;
import com.pulso.finance.dto.RecurringExpenseResponse;
import com.pulso.finance.service.RecurringExpenseService;

import jakarta.validation.Valid;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Gastos fijos mensuales. Protegido por la regla /api/admin/** (rol ADMIN).
 */
@RestController
@RequestMapping("/api/admin/recurring-expenses")
public class RecurringExpenseController {

    private final RecurringExpenseService service;

    public RecurringExpenseController(RecurringExpenseService service) {
        this.service = service;
    }

    @GetMapping
    public List<RecurringExpenseResponse> findAll() {
        return service.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringExpenseResponse create(@Valid @RequestBody RecurringExpenseRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public RecurringExpenseResponse update(
            @PathVariable Long id,
            @Valid @RequestBody RecurringExpenseRequest request) {
        return service.update(id, request);
    }

    /** Deja de generarse cada mes; los gastos ya creados se conservan. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long id) {
        service.deactivate(id);
    }

    @PatchMapping("/{id}/reactivate")
    public RecurringExpenseResponse reactivate(@PathVariable Long id) {
        return service.reactivate(id);
    }
}

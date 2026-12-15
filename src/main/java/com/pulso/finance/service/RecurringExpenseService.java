package com.pulso.finance.service;

import com.pulso.finance.dto.RecurringExpenseRequest;
import com.pulso.finance.dto.RecurringExpenseResponse;
import com.pulso.finance.entity.Expense;
import com.pulso.finance.entity.RecurringExpense;
import com.pulso.finance.repository.ExpenseRepository;
import com.pulso.finance.repository.RecurringExpenseRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gastos fijos mensuales. Cada día (y al arrancar, por si el servidor estuvo
 * apagado) se crean los gastos de los meses cuyo día de cargo ya ha llegado.
 * Los gastos generados son gastos normales: se pueden editar o borrar sueltos.
 */
@Service
public class RecurringExpenseService {

    private static final Logger log = LoggerFactory.getLogger(RecurringExpenseService.class);
    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    // Como mucho se dan de alta gastos fijos con dos años de antigüedad
    private static final int MAX_MONTHS_BACK = 24;

    private final RecurringExpenseRepository repository;
    private final ExpenseRepository expenseRepository;
    private final Clock clock;

    @Autowired
    public RecurringExpenseService(RecurringExpenseRepository repository, ExpenseRepository expenseRepository) {
        this(repository, expenseRepository, Clock.system(ZONE));
    }

    RecurringExpenseService(RecurringExpenseRepository repository, ExpenseRepository expenseRepository, Clock clock) {
        this.repository = repository;
        this.expenseRepository = expenseRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RecurringExpenseResponse> findAll() {
        LocalDate today = LocalDate.now(clock);
        return repository.findAllByOrderByActiveDescConceptAsc().stream()
                .map(recurring -> RecurringExpenseResponse.fromEntity(recurring, nextChargeDate(recurring, today)))
                .toList();
    }

    @Transactional
    public RecurringExpenseResponse create(RecurringExpenseRequest request) {
        RecurringExpense recurring = new RecurringExpense();
        applyFields(recurring, request);
        repository.save(recurring);
        return afterSave(recurring);
    }

    @Transactional
    public RecurringExpenseResponse update(Long id, RecurringExpenseRequest request) {
        RecurringExpense recurring = findEntity(id);
        applyFields(recurring, request);
        return afterSave(recurring);
    }

    /** Deja de generarse. Los gastos ya creados se conservan. */
    @Transactional
    public void deactivate(Long id) {
        RecurringExpense recurring = findEntity(id);
        recurring.setActive(false);
    }

    @Transactional
    public RecurringExpenseResponse reactivate(Long id) {
        RecurringExpense recurring = findEntity(id);
        recurring.setActive(true);
        return afterSave(recurring);
    }

    @Scheduled(cron = "0 15 0 * * *", zone = "Europe/Madrid")
    @Transactional
    public void generateAllDue() {
        LocalDate today = LocalDate.now(clock);
        int created = 0;
        for (RecurringExpense recurring : repository.findByActiveTrue()) {
            created += generateDue(recurring, today);
        }
        if (created > 0) {
            log.info("Gastos fijos: creados {} gastos del mes", created);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void generateOnStartup() {
        generateAllDue();
    }

    /** Crea los gastos pendientes de este gasto fijo hasta hoy. Devuelve cuántos ha creado. */
    int generateDue(RecurringExpense recurring, LocalDate today) {
        if (!recurring.isActive()) {
            return 0;
        }

        YearMonth month = firstPendingMonth(recurring);
        YearMonth until = YearMonth.from(today);
        if (recurring.getEndMonth() != null && YearMonth.from(recurring.getEndMonth()).isBefore(until)) {
            until = YearMonth.from(recurring.getEndMonth());
        }

        int created = 0;
        while (!month.isAfter(until)) {
            LocalDate chargeDate = chargeDate(recurring, month);
            if (chargeDate.isAfter(today)) {
                break;
            }

            Expense expense = new Expense();
            expense.setConcept(recurring.getConcept());
            expense.setCategory(recurring.getCategory());
            expense.setAmount(recurring.getAmount());
            expense.setExpenseDate(chargeDate);
            expense.setNotes(recurring.getNotes() == null || recurring.getNotes().isBlank()
                    ? "Gasto fijo mensual"
                    : recurring.getNotes());
            expense.setRecurringExpenseId(recurring.getId());
            expenseRepository.save(expense);

            recurring.setLastGeneratedMonth(month.atDay(1));
            created++;
            month = month.plusMonths(1);
        }
        return created;
    }

    LocalDate nextChargeDate(RecurringExpense recurring, LocalDate today) {
        if (!recurring.isActive()) {
            return null;
        }
        YearMonth month = firstPendingMonth(recurring);
        if (recurring.getEndMonth() != null && month.isAfter(YearMonth.from(recurring.getEndMonth()))) {
            return null;
        }
        return chargeDate(recurring, month);
    }

    private RecurringExpenseResponse afterSave(RecurringExpense recurring) {
        LocalDate today = LocalDate.now(clock);
        generateDue(recurring, today);
        return RecurringExpenseResponse.fromEntity(recurring, nextChargeDate(recurring, today));
    }

    private static YearMonth firstPendingMonth(RecurringExpense recurring) {
        return recurring.getLastGeneratedMonth() == null
                ? YearMonth.from(recurring.getStartMonth())
                : YearMonth.from(recurring.getLastGeneratedMonth()).plusMonths(1);
    }

    /** El día indicado o, en meses más cortos (p. ej. día 31 en febrero), el último día. */
    private static LocalDate chargeDate(RecurringExpense recurring, YearMonth month) {
        return month.atDay(Math.min(recurring.getDayOfMonth(), month.lengthOfMonth()));
    }

    private void applyFields(RecurringExpense recurring, RecurringExpenseRequest request) {
        YearMonth current = YearMonth.now(clock);
        YearMonth start = request.startMonth() != null ? request.startMonth() : current;

        if (start.isBefore(current.minusMonths(MAX_MONTHS_BACK))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El primer mes no puede ser de hace más de dos años");
        }
        if (request.endMonth() != null && request.endMonth().isBefore(start)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El último mes no puede ser anterior al primero");
        }
        // Si se cambia el mes de inicio a uno posterior a lo ya generado, se respeta lo generado
        if (recurring.getLastGeneratedMonth() != null
                && start.isAfter(YearMonth.from(recurring.getLastGeneratedMonth()))) {
            recurring.setLastGeneratedMonth(start.minusMonths(1).atDay(1));
        }

        recurring.setConcept(request.concept().trim());
        recurring.setCategory(request.category());
        recurring.setAmount(request.amount());
        recurring.setDayOfMonth(request.dayOfMonth());
        recurring.setStartMonth(start.atDay(1));
        recurring.setEndMonth(request.endMonth() == null ? null : request.endMonth().atDay(1));
        recurring.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
    }

    private RecurringExpense findEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se ha encontrado el gasto fijo"));
    }
}

package com.pulso.finance.service;

import com.pulso.finance.dto.ExpenseRequest;
import com.pulso.finance.dto.ExpenseResponse;
import com.pulso.finance.entity.Expense;
import com.pulso.finance.repository.ExpenseRepository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ExpenseService {

    private final ExpenseRepository repository;

    public ExpenseService(ExpenseRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findExpenses(LocalDate from, LocalDate to) {
        List<Expense> expenses;

        if (from == null && to == null) {
            expenses = repository.findAllByOrderByExpenseDateDescIdDesc();
        } else {
            LocalDate start = from != null ? from : LocalDate.of(1970, 1, 1);
            LocalDate end = to != null ? to : LocalDate.of(9999, 12, 31);

            if (end.isBefore(start)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La fecha final no puede ser anterior a la inicial");
            }

            expenses = repository.findByExpenseDateBetweenOrderByExpenseDateDescIdDesc(start, end);
        }

        return expenses.stream().map(ExpenseResponse::fromEntity).toList();
    }

    public ExpenseResponse create(ExpenseRequest request) {
        Expense expense = new Expense();
        applyFields(expense, request);
        return ExpenseResponse.fromEntity(repository.save(expense));
    }

    public ExpenseResponse update(Long id, ExpenseRequest request) {
        Expense expense = findEntity(id);
        applyFields(expense, request);
        return ExpenseResponse.fromEntity(repository.save(expense));
    }

    public void delete(Long id) {
        repository.delete(findEntity(id));
    }

    private Expense findEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se ha encontrado el gasto"));
    }

    private void applyFields(Expense expense, ExpenseRequest request) {
        expense.setConcept(request.concept().trim());
        expense.setCategory(request.category());
        expense.setAmount(request.amount());
        expense.setExpenseDate(request.expenseDate());
        expense.setNotes(
                request.notes() == null || request.notes().isBlank()
                        ? null
                        : request.notes().trim());
    }
}

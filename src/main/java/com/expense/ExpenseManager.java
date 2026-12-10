package com.expense;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Validates changes and publishes them only after successful persistence. */
public final class ExpenseManager {
    private static final Logger LOG = LogManager.getLogger(ExpenseManager.class);
    private static final List<String> CATEGORIES = List.of("Еда", "Транспорт", "Развлечения",
            "Здоровье", "Одежда", "Коммунальные услуги", "Связь/Интернет", "Обучение", "Подарки", "Прочее");
    private final ExpenseRepository repository;
    private List<Expense> expenses;

    public ExpenseManager(ExpenseRepository repository) throws IOException {
        this.repository = repository;
        reload();
    }

    static String normalizeCategory(String category) {
        for (String known : CATEGORIES) {
            if (known.equals(category) || category.endsWith(" " + known)) return known;
        }
        return category;
    }

    public Path getDataPath() { return repository.getPath(); }
    public List<String> getCategories() {
        LinkedHashSet<String> categories = new LinkedHashSet<>(CATEGORIES);
        expenses.forEach(e -> categories.add(e.getCategory()));
        return List.copyOf(categories);
    }
    public void reload() throws IOException {
        List<Expense> loaded = repository.load();
        expenses = List.copyOf(loaded);
        LOG.info("Loaded {} expenses from {}", expenses.size(), repository.getPath());
    }
    public void addExpense(Expense expense) throws IOException {
        validate(expense);
        List<Expense> next = new ArrayList<>(expenses);
        next.add(expense);
        commit(next);
    }
    public void updateExpense(Expense original, Expense replacement) throws IOException {
        validate(replacement);
        List<Expense> next = new ArrayList<>(expenses);
        int index = next.indexOf(original);
        if (index < 0) throw new IllegalArgumentException("Запись уже удалена. Обновите список.");
        next.set(index, replacement);
        commit(next);
    }
    public void deleteExpense(Expense expense) throws IOException {
        List<Expense> next = new ArrayList<>(expenses);
        if (!next.remove(expense)) throw new IllegalArgumentException("Запись не найдена.");
        commit(next);
    }
    private void validate(Expense expense) {
        if (!getCategories().contains(expense.getCategory())) {
            throw new IllegalArgumentException("Выберите категорию из списка.");
        }
    }
    private void commit(List<Expense> next) throws IOException {
        repository.save(next);
        expenses = List.copyOf(next);
        LOG.info("Saved {} expenses", expenses.size());
    }
    public List<Expense> getAllExpensesSortedByDate() {
        return expenses.stream().sorted(Comparator.comparing(Expense::getDateTime).reversed())
                .collect(Collectors.toList());
    }
    public List<Expense> getExpensesByCategory(String category) {
        return getAllExpensesSortedByDate().stream()
                .filter(e -> category == null || category.equals(e.getCategory())).collect(Collectors.toList());
    }
    public static BigDecimal total(List<Expense> items) {
        return items.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    public BigDecimal getTotalSpent() { return total(expenses); }
    public static Map<String, BigDecimal> categoryTotals(List<Expense> items) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        items.forEach(e -> result.merge(e.getCategory(), e.getAmount(), BigDecimal::add));
        return result;
    }
    public static Map<LocalDate, BigDecimal> dailyTotals(List<Expense> items, LocalDate end, int days) {
        if (days < 1) throw new IllegalArgumentException("Количество дней должно быть положительным.");
        Map<LocalDate, BigDecimal> result = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) result.put(end.minusDays(i), BigDecimal.ZERO);
        items.forEach(e -> result.computeIfPresent(e.getDateTime().toLocalDate(),
                (date, sum) -> sum.add(e.getAmount())));
        return result;
    }
}

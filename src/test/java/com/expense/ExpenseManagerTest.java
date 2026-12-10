package com.expense;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ExpenseManagerTest {
    @TempDir Path directory;
    private CsvExpenseRepository repository() {
        return new CsvExpenseRepository(directory.resolve("expenses.csv"), directory.resolve("expenses.json"));
    }
    private Expense expense(String amount, String comment) {
        return new Expense(new BigDecimal(amount), "Еда", LocalDate.of(2026, 9, 29).atTime(12, 30), comment);
    }
    @Test void csvRoundTripPreservesRussianQuotesSeparatorsAndNewlines() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        manager.addExpense(expense("1250.50", "Обед; \"кафе\"\r\nВторая строка"));
        ExpenseManager reopened = new ExpenseManager(repository());
        Expense result = reopened.getAllExpensesSortedByDate().get(0);
        assertEquals("Обед; \"кафе\"\r\nВторая строка", result.getComment());
        assertEquals(new BigDecimal("1250.50"), result.getAmount());
        assertEquals("Еда", result.getCategory());
        assertTrue(Files.readString(manager.getDataPath()).startsWith("\uFEFF"));
    }
    @Test void addUpdateDeletePersistInOneFile() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        Expense first = expense("10", "");
        manager.addExpense(first);
        Expense second = expense("20", "");
        manager.updateExpense(first, second);
        assertEquals(new BigDecimal("20.00"), new ExpenseManager(repository()).getTotalSpent());
        manager.deleteExpense(second);
        assertTrue(new ExpenseManager(repository()).getAllExpensesSortedByDate().isEmpty());
        try (var files = Files.list(directory)) { assertEquals(1, files.count()); }
    }
    @Test void moneyIsExactAndInputIsValidated() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        manager.addExpense(expense("0.10", ""));
        manager.addExpense(expense("0.20", ""));
        assertEquals(new BigDecimal("0.30"), manager.getTotalSpent());
        assertThrows(IllegalArgumentException.class, () -> expense("0", ""));
        assertThrows(IllegalArgumentException.class, () -> expense("-1", ""));
        assertThrows(IllegalArgumentException.class, () -> expense("1.001", ""));
        assertThrows(IllegalArgumentException.class, () -> manager.addExpense(
                new Expense(BigDecimal.ONE, "Неизвестная", LocalDate.now().atStartOfDay(), "")));
    }
    @Test void failedSaveDoesNotChangeMemory() throws Exception {
        ExpenseRepository broken = new ExpenseRepository() {
            public List<Expense> load() { return List.of(); }
            public void save(List<Expense> values) throws IOException { throw new IOException("disk full"); }
            public Path getPath() { return directory.resolve("broken.csv"); }
        };
        ExpenseManager manager = new ExpenseManager(broken);
        assertThrows(IOException.class, () -> manager.addExpense(expense("10", "")));
        assertEquals(BigDecimal.ZERO, manager.getTotalSpent());
    }
    @Test void externalChangesAreNotOverwritten() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        Path path = manager.getDataPath();
        Files.writeString(path, "changed externally");
        assertThrows(IOException.class, () -> manager.addExpense(expense("10", "")));
        assertEquals("changed externally", Files.readString(path));
        assertEquals(BigDecimal.ZERO, manager.getTotalSpent());
    }
    @Test void corruptCsvIsNotSilentlyReplaced() throws Exception {
        Path path = directory.resolve("expenses.csv");
        Files.writeString(path, "\"broken");
        assertThrows(IOException.class, () -> new ExpenseManager(repository()));
        assertEquals("\"broken", Files.readString(path));
    }
    @Test void migrationIgnoresComputedJsonFieldAndRunsOnlyOnce() throws Exception {
        String old = "[{\"amount\":1000.0,\"category\":\"🚗 Транспорт\","
                + "\"dateTime\":\"2026-09-17T13:36:53.4408904\",\"comment\":null,"
                + "\"formattedDateTime\":\"17.09.2026 13:36\"}]";
        Path legacy = directory.resolve("expenses.json");
        Files.writeString(legacy, old, StandardCharsets.UTF_8);
        ExpenseManager manager = new ExpenseManager(repository());
        assertEquals(new BigDecimal("1000.00"), manager.getTotalSpent());
        assertEquals("Транспорт", manager.getAllExpensesSortedByDate().get(0).getCategory());
        assertEquals(old, Files.readString(legacy));
        manager.deleteExpense(manager.getAllExpensesSortedByDate().get(0));
        assertEquals(BigDecimal.ZERO, new ExpenseManager(repository()).getTotalSpent());
    }
    @Test void malformedLegacyJsonDoesNotCreateEmptyLedger() throws Exception {
        Files.writeString(directory.resolve("expenses.json"), "not json");
        assertThrows(IOException.class, () -> new ExpenseManager(repository()));
        assertFalse(Files.exists(directory.resolve("expenses.csv")));
    }
    @Test void dailyTotalsRespectYearBoundary() {
        LocalDate today = LocalDate.of(2026, 1, 2);
        Expense old = new Expense(new BigDecimal("100"), "Еда", today.minusYears(1).atStartOfDay(), "");
        Expense recent = new Expense(new BigDecimal("25"), "Еда", today.minusDays(2).atStartOfDay(), "");
        var totals = ExpenseManager.dailyTotals(List.of(old, recent), today, 7);
        assertEquals(new BigDecimal("25.00"), totals.get(LocalDate.of(2025, 12, 31)));
        assertEquals(BigDecimal.ZERO, totals.get(today));
        assertEquals(7, totals.size());
    }
    @Test void categoryFilterAndTotals() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        manager.addExpense(expense("25", ""));
        manager.addExpense(new Expense(new BigDecimal("75"), "Транспорт", LocalDate.now().atStartOfDay(), ""));
        assertEquals(10, manager.getCategories().size());
        assertEquals(1, manager.getExpensesByCategory("Еда").size());
        assertEquals(new BigDecimal("25.00"),
                ExpenseManager.categoryTotals(manager.getAllExpensesSortedByDate()).get("Еда"));
    }
    @Test void excelReportContainsOnlyProvidedRowsAndNumericMoney() throws Exception {
        Path target = directory.resolve("report.xlsx");
        ExcelExporter.export(List.of(expense("1250.50", "=1+1")), target);
        try (var in = Files.newInputStream(target); var workbook = new XSSFWorkbook(in)) {
            var sheet = workbook.getSheet("Расходы");
            assertEquals(1250.5, sheet.getRow(1).getCell(2).getNumericCellValue());
            assertEquals("=1+1", sheet.getRow(1).getCell(3).getStringCellValue());
            assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, sheet.getRow(1).getCell(3).getCellType());
            assertEquals(2, sheet.getLastRowNum());
            assertEquals(1.0, workbook.getSheet("По категориям").getRow(1).getCell(2).getNumericCellValue());
        }
    }
    @Test void failedReloadKeepsCurrentData() throws Exception {
        ExpenseManager manager = new ExpenseManager(repository());
        manager.addExpense(expense("12", ""));
        Files.writeString(manager.getDataPath(), "invalid");
        assertThrows(IOException.class, manager::reload);
        assertEquals(new BigDecimal("12.00"), manager.getTotalSpent());
    }
}

package com.expense;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.io.IOException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class ExcelExporter {
    private static final Logger logger = LogManager.getLogger(ExcelExporter.class);

    // ВСЕГДА ОДИН И ТОТ ЖЕ ФАЙЛ
    private static final String FILE_NAME = "expenses.xlsx";

    public static String exportAll(ExpenseManager manager) throws IOException {
        List<Expense> allExpenses = manager.getAllExpensesSortedByDate();
        logger.info("Экспорт {} трат в {}", allExpenses.size(), FILE_NAME);

        Workbook workbook = new XSSFWorkbook();

        // Лист 1: Все траты
        Sheet sheetAll = workbook.createSheet("Все траты");
        createExpenseSheet(sheetAll, allExpenses);

        // Лист 2: Статистика по категориям
        Sheet sheetStats = workbook.createSheet("Статистика");
        createStatsSheet(sheetStats, allExpenses, manager);

        // Листы по месяцам
        Set<YearMonth> months = allExpenses.stream()
                .map(e -> YearMonth.from(e.getDateTime()))
                .collect(Collectors.toCollection(TreeSet::new));

        for (YearMonth m : months) {
            String monthKey = m.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            List<Expense> monthExpenses = allExpenses.stream()
                    .filter(e -> YearMonth.from(e.getDateTime()).equals(m))
                    .collect(Collectors.toList());

            Sheet monthSheet = workbook.createSheet(monthKey);
            createExpenseSheet(monthSheet, monthExpenses);
        }

        // Перезаписываем тот же файл
        try (FileOutputStream out = new FileOutputStream(FILE_NAME)) {
            workbook.write(out);
        }
        workbook.close();

        logger.info("Файл обновлён: {}", FILE_NAME);
        return FILE_NAME;
    }

    private static void createExpenseSheet(Sheet sheet, List<Expense> expenses) {
        CellStyle headerStyle = sheet.getWorkbook().createCellStyle();
        Font headerFont = sheet.getWorkbook().createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        int rowNum = 0;
        Row header = sheet.createRow(rowNum++);
        String[] titles = {"Дата и время", "Категория", "Сумма", "Комментарий"};
        for (int i = 0; i < titles.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(titles[i]);
            cell.setCellStyle(headerStyle);
        }

        for (Expense e : expenses) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(e.getFormattedDateTime());
            row.createCell(1).setCellValue(e.getCategory());
            row.createCell(2).setCellValue(e.getAmount());
            row.createCell(3).setCellValue(e.getComment() != null ? e.getComment() : "");
        }

        Row totalRow = sheet.createRow(rowNum);
        totalRow.createCell(0).setCellValue("ИТОГО:");
        totalRow.createCell(2).setCellValue(expenses.stream().mapToDouble(Expense::getAmount).sum());

        for (int i = 0; i < 4; i++) sheet.autoSizeColumn(i);
    }

    private static void createStatsSheet(Sheet sheet, List<Expense> expenses, ExpenseManager manager) {
        CellStyle headerStyle = sheet.getWorkbook().createCellStyle();
        Font headerFont = sheet.getWorkbook().createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        int rowNum = 0;
        Row header = sheet.createRow(rowNum++);
        String[] titles = {"Категория", "Сумма", "Процент"};
        for (int i = 0; i < titles.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(titles[i]);
            cell.setCellStyle(headerStyle);
        }

        double total = expenses.stream().mapToDouble(Expense::getAmount).sum();

        for (String cat : manager.getCategories()) {
            double sum = expenses.stream()
                    .filter(e -> e.getCategory().equals(cat))
                    .mapToDouble(Expense::getAmount)
                    .sum();
            if (sum == 0) continue;

            double perc = total == 0 ? 0 : (sum / total) * 100;
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(cat);
            row.createCell(1).setCellValue(sum);
            row.createCell(2).setCellValue(perc);
        }

        Row totalRow = sheet.createRow(rowNum);
        totalRow.createCell(0).setCellValue("ИТОГО");
        totalRow.createCell(1).setCellValue(total);
        totalRow.createCell(2).setCellValue(100.0);

        for (int i = 0; i < 3; i++) sheet.autoSizeColumn(i);
    }
}
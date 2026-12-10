package com.expense;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A single UTF-8 CSV ledger, with atomic replacement and one-time JSON migration. */
public final class CsvExpenseRepository implements ExpenseRepository {
    private static final List<String> HEADER = List.of("Дата и время", "Категория", "Сумма", "Комментарий");
    private final Path path;
    private final Path legacyPath;
    private byte[] loadedBytes;
    private boolean loaded;

    public CsvExpenseRepository(Path path, Path legacyPath) {
        this.path = path.toAbsolutePath().normalize();
        this.legacyPath = legacyPath;
    }

    @Override public Path getPath() { return path; }

    @Override public List<Expense> load() throws IOException {
        if (!Files.exists(path)) {
            loadedBytes = null;
            loaded = true;
            List<Expense> migrated = readLegacy();
            save(migrated);
            return migrated;
        }
        byte[] bytes = Files.readAllBytes(path);
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        List<List<String>> rows = parse(text);
        if (rows.isEmpty() || !rows.get(0).equals(HEADER)) {
            throw new IOException("Некорректный заголовок CSV: " + path);
        }
        List<Expense> result = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            try {
                if (row.size() != 4) throw new IllegalArgumentException("Ожидаются четыре столбца.");
                result.add(new Expense(new BigDecimal(row.get(2).replace(',', '.')),
                        row.get(1), LocalDateTime.parse(row.get(0)), row.get(3)));
            } catch (RuntimeException ex) {
                throw new IOException("Ошибка в записи CSV №" + i + ": " + ex.getMessage(), ex);
            }
        }
        loadedBytes = bytes;
        loaded = true;
        return result;
    }

    private List<Expense> readLegacy() throws IOException {
        List<Expense> result = new ArrayList<>();
        if (legacyPath == null || !Files.exists(legacyPath)) return result;
        try {
            JsonNode root = new ObjectMapper().readTree(legacyPath.toFile());
            if (root == null || !root.isArray()) throw new IOException("Ожидается массив расходов в JSON.");
            for (JsonNode node : root) {
                String category = node.path("category").asText();
                category = ExpenseManager.normalizeCategory(category);
                result.add(new Expense(new BigDecimal(node.path("amount").asText()),
                        category, LocalDateTime.parse(node.path("dateTime").asText()),
                        node.path("comment").isNull() ? "" : node.path("comment").asText("")));
            }
            return result;
        } catch (RuntimeException ex) {
            throw new IOException("Не удалось перенести расходы из JSON. Исходный файл сохранён.", ex);
        }
    }

    @Override public void save(List<Expense> expenses) throws IOException {
        if (!loaded) throw new IOException("Перед сохранением необходимо загрузить данные.");
        // Detect edits from Excel or another application instance before replacing the ledger.
        byte[] current = Files.exists(path) ? Files.readAllBytes(path) : null;
        if (!java.util.Arrays.equals(current, loadedBytes)) {
            throw new IOException("Файл изменён другой программой. Нажмите «Перечитать CSV».");
        }
        StringBuilder text = new StringBuilder("\uFEFF");
        appendRow(text, HEADER);
        for (Expense e : expenses) {
            appendRow(text, List.of(e.getDateTime().toString(), e.getCategory(),
                    e.getAmount().toPlainString().replace('.', ','), e.getComment()));
        }
        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "expenses-", ".tmp");
        try {
            Files.write(temporary, bytes);
            // No non-atomic fallback: a failed replacement must leave the ledger intact.
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            loadedBytes = bytes;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void appendRow(StringBuilder target, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) target.append(';');
            target.append('"').append(values.get(i).replace("\"", "\"\"")).append('"');
        }
        target.append("\r\n");
    }

    /** Parses quoted fields, including embedded separators, quotes and line breaks. */
    static List<List<String>> parse(String text) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean closed = false;
        boolean started = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                        closed = true;
                    }
                } else field.append(c);
                continue;
            }
            if (c == ';' || c == '\r' || c == '\n') {
                row.add(field.toString());
                field.setLength(0);
                closed = false;
                started = false;
                if (c != ';') {
                    rows.add(row);
                    row = new ArrayList<>();
                    if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                }
            } else if (c == '"' && !started && !closed) {
                quoted = true;
                started = true;
            } else {
                if (closed || c == '"') throw new IOException("Неверное экранирование CSV.");
                field.append(c);
                started = true;
            }
        }
        if (quoted) throw new IOException("Незакрытая кавычка в CSV.");
        if (started || closed || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }
}

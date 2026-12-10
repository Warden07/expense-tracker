package com.expense;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Storage boundary independent of the graphical interface. */
public interface ExpenseRepository {
    List<Expense> load() throws IOException;
    void save(List<Expense> expenses) throws IOException;
    Path getPath();
}

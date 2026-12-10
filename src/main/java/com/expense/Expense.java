package com.expense;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Expense {
    private double amount;
    private String category;
    private LocalDateTime dateTime;
    private String comment;

    public Expense() {}

    public Expense(double amount, String category, LocalDateTime dateTime, String comment) {
        this.amount = amount;
        this.category = category;
        this.dateTime = dateTime;
        this.comment = comment;
    }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public LocalDateTime getDateTime() { return dateTime; }
    public void setDateTime(LocalDateTime dateTime) { this.dateTime = dateTime; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public String getFormattedDateTime() {
        if (dateTime == null) return "";
        return dateTime.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
    }

    @Override
    public String toString() {
        return getFormattedDateTime() + " | " + category + " | " + amount + " | " + (comment != null ? comment : "");
    }
}
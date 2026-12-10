package com.expense;

import javafx.animation.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Random;

public class MainFX extends Application {
    private static final Logger logger = LogManager.getLogger(MainFX.class);
    private ExpenseManager manager = new ExpenseManager();
    private Random random = new Random();
    private DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private TextField amountField, commentField, dateField;
    private ComboBox<String> categoryCombo;
    private Label totalLabel, countLabel, avgLabel, maxLabel, minLabel, statusLabel;
    private PieChart pieChart;
    private BarChart<String, Number> barChart;
    private VBox root;

    private final String[] errorMessages = {
        "🤦 Ай-ай-ай! Только цифры!",
        "😱 Это не число!",
        "🧐 Ну-ка, пересчитай!",
        "📉 Только цифры, друг!",
        "💸 Деньги любят счёт!",
        "🚫 Буквы не катят!",
        "😡 Введи число, умоляю!",
        "🤡 Серьёзно? Буквы?",
        "🎯 Попробуй с цифрами!",
        "👀 Я вижу буквы, а надо цифры!"
    };

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("💰 Финансовый трекер");
        primaryStage.setMinWidth(700);
        primaryStage.setMinHeight(650);

        // ===== СОХРАНЕНИЕ ПРИ ЗАКРЫТИИ ОКНА =====
        primaryStage.setOnCloseRequest(event -> {
            logger.info("Закрытие окна — принудительное сохранение");
            manager.saveNow();
        });

        // ===== СОХРАНЕНИЕ ПРИ ЗАВЕРШЕНИИ JVM (даже при аварийном выходе) =====
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutdown hook — сохраняю данные");
            manager.saveNow();
        }));

        // ---- Панель добавления ----
        GridPane inputGrid = new GridPane();
        inputGrid.setHgap(10);
        inputGrid.setVgap(10);
        inputGrid.setPadding(new Insets(10));
        inputGrid.setStyle("-fx-background-color: #f0f0f0; -fx-border-radius: 10;");

        inputGrid.add(new Label("💸 Сумма:"), 0, 0);
        amountField = new TextField();
        amountField.setPromptText("0.00");
        amountField.setPrefWidth(120);
        inputGrid.add(amountField, 1, 0);

        inputGrid.add(new Label("📂 Категория:"), 0, 1);
        categoryCombo = new ComboBox<>(FXCollections.observableArrayList(manager.getCategories()));
        categoryCombo.setValue(manager.getCategories().get(0));
        inputGrid.add(categoryCombo, 1, 1);

        inputGrid.add(new Label("📅 Дата (дд.ММ.гггг):"), 0, 2);
        dateField = new TextField(LocalDate.now().format(dateFormatter));
        dateField.setPrefWidth(120);
        inputGrid.add(dateField, 1, 2);

        inputGrid.add(new Label("✏️ Комментарий:"), 0, 3);
        commentField = new TextField();
        commentField.setPromptText("Необязательно");
        commentField.setPrefWidth(180);
        inputGrid.add(commentField, 1, 3);

        Button addBtn = new Button("➕ Добавить трату");
        addBtn.setStyle("-fx-font-size: 14px; -fx-background-color: #4CAF50; -fx-text-fill: white; -fx-border-radius: 5px;");
        addBtn.setOnAction(e -> {
            animateButton(addBtn);
            addExpense();
        });
        inputGrid.add(addBtn, 1, 4);

        // ---- Статус ----
        statusLabel = new Label("📂 Загружено трат: " + manager.getCount()
                + "   |   💾 Файл: " + manager.getDataFilePath());
        statusLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #555; -fx-padding: 5 0 0 0;");

        // ---- Статистика ----
        HBox statsRow = new HBox(15);
        statsRow.setAlignment(Pos.CENTER);
        statsRow.setPadding(new Insets(5));
        totalLabel = new Label("💰 0.00");
        countLabel = new Label("🧾 0");
        avgLabel = new Label("📊 0.00");
        maxLabel = new Label("⬆ 0.00");
        minLabel = new Label("⬇ 0.00");
        for (Label l : new Label[]{totalLabel, countLabel, avgLabel, maxLabel, minLabel}) {
            l.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        }
        statsRow.getChildren().addAll(totalLabel, countLabel, avgLabel, maxLabel, minLabel);

        // ---- Графики ----
        pieChart = new PieChart();
        pieChart.setPrefSize(220, 220);
        pieChart.setLabelsVisible(true);
        pieChart.setLegendVisible(false);

        CategoryAxis xAxis = new CategoryAxis();
        NumberAxis yAxis = new NumberAxis();
        barChart = new BarChart<>(xAxis, yAxis);
        barChart.setTitle("Расходы за 7 дней");
        barChart.setPrefHeight(180);
        barChart.setLegendVisible(false);
        barChart.setAnimated(true);

        HBox chartsBox = new HBox(20, pieChart, barChart);
        chartsBox.setAlignment(Pos.CENTER);
        chartsBox.setPadding(new Insets(5));

        // ---- Кнопки ----
        Button refreshBtn = new Button("🔄 Обновить");
        refreshBtn.setStyle("-fx-font-size: 13px; -fx-background-color: #008CBA; -fx-text-fill: white; -fx-border-radius: 5px;");
        refreshBtn.setOnAction(e -> {
            animateButton(refreshBtn);
            refreshAll();
        });

        Button exportBtn = new Button("📊 Сохранить в Excel (один файл)");
        exportBtn.setStyle("-fx-font-size: 13px; -fx-background-color: #f44336; -fx-text-fill: white; -fx-border-radius: 5px;");
        exportBtn.setOnAction(e -> {
            animateButton(exportBtn);
            exportExcel();
        });

        HBox buttonBox = new HBox(15, refreshBtn, exportBtn);
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setPadding(new Insets(10));

        // ---- Главный контейнер ----
        root = new VBox(8, inputGrid, statusLabel, statsRow, chartsBox, buttonBox);
        root.setPadding(new Insets(15));
        root.setStyle("-fx-background-color: #ffffff;");

        Scene scene = new Scene(root, 800, 700);
        primaryStage.setScene(scene);
        primaryStage.show();

        FadeTransition fade = new FadeTransition(Duration.seconds(0.4), root);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();

        refreshAll();
        logger.info("GUI запущен. Траты: {}", manager.getCount());
        logger.info("Файл данных: {}", manager.getDataFilePath());
    }

    private void addExpense() {
        try {
            String amountText = amountField.getText().replace(',', '.').trim();
            if (!amountText.matches("^\\d+(\\.\\d+)?$")) {
                showRandomError("Сумма должна быть числом! 😡");
                return;
            }
            double amount = Double.parseDouble(amountText);

            LocalDate date;
            try {
                date = LocalDate.parse(dateField.getText().trim(), dateFormatter);
            } catch (Exception ex) {
                showRandomError("Неверный формат даты! Используй дд.ММ.гггг");
                return;
            }

            String category = categoryCombo.getValue();
            String comment = commentField.getText().trim();
            if (comment.isEmpty()) comment = null;

            manager.addExpense(amount, category, LocalDateTime.of(date, LocalTime.now()), comment);
            refreshAll();
            amountField.clear();
            commentField.clear();
        } catch (Exception ex) {
            logger.error("Ошибка ввода", ex);
            showRandomError("Что-то пошло не так... Попробуй ещё раз!");
        }
    }

    private void showRandomError(String defaultMsg) {
        String msg = errorMessages[random.nextInt(errorMessages.length)];
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка ввода");
        alert.setHeaderText("😅 " + msg);
        alert.setContentText(defaultMsg);
        alert.showAndWait();
    }

    private void refreshAll() {
        refreshStats();
        refreshPieChart();
        refreshBarChart();
        statusLabel.setText("📂 Загружено трат: " + manager.getCount()
                + "   |   💾 Файл: " + manager.getDataFilePath());
    }

    private void refreshStats() {
        totalLabel.setText(String.format("💰 %.2f", manager.getTotalSpent()));
        countLabel.setText("🧾 " + manager.getCount());
        avgLabel.setText(String.format("📊 %.2f", manager.getAverage()));
        maxLabel.setText(String.format("⬆ %.2f", manager.getMax()));
        minLabel.setText(String.format("⬇ %.2f", manager.getMin()));
        animateLabel(totalLabel);
    }

    private void refreshPieChart() {
        ObservableList<PieChart.Data> data = FXCollections.observableArrayList();
        double total = manager.getTotalSpent();
        for (Map.Entry<String, Double> entry : manager.getCategoryTotals().entrySet()) {
            double perc = total == 0 ? 0 : (entry.getValue() / total) * 100;
            data.add(new PieChart.Data(entry.getKey() + " " + String.format("%.0f%%", perc), entry.getValue()));
        }
        pieChart.setData(data);
        for (PieChart.Data d : data) {
            if (d.getNode() != null) {
                d.getNode().setScaleX(0);
                d.getNode().setScaleY(0);
                ScaleTransition st = new ScaleTransition(Duration.millis(300), d.getNode());
                st.setFromX(0);
                st.setFromY(0);
                st.setToX(1);
                st.setToY(1);
                st.play();
            }
        }
    }

    private void refreshBarChart() {
        Map<String, Double> daily = manager.getDailyTotals(7);
        BarChart.Series<String, Number> series = new BarChart.Series<>();
        series.setName("Расходы");
        for (Map.Entry<String, Double> entry : daily.entrySet()) {
            series.getData().add(new BarChart.Data<>(entry.getKey(), entry.getValue()));
        }
        barChart.getData().clear();
        barChart.getData().add(series);
    }

    private void exportExcel() {
        try {
            String filename = ExcelExporter.exportAll(manager);
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Экспорт выполнен");
            alert.setHeaderText("✅ Всё сохранено в один файл");
            alert.setContentText("📂 Файл: " + filename
                + "\n📊 Всего записей: " + manager.getCount()
                + "\n\n💡 Файл всегда один и тот же — при следующем экспорте он перезапишется.");
            alert.showAndWait();
        } catch (Exception ex) {
            logger.error("Ошибка экспорта", ex);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка экспорта");
            alert.setContentText("Не удалось сохранить Excel: " + ex.getMessage());
            alert.showAndWait();
        }
    }

    private void animateButton(Button btn) {
        ScaleTransition scale = new ScaleTransition(Duration.millis(150), btn);
        scale.setFromX(1);
        scale.setFromY(1);
        scale.setToX(1.1);
        scale.setToY(1.1);
        scale.setAutoReverse(true);
        scale.setCycleCount(2);
        scale.play();
    }

    private void animateLabel(Label label) {
        ScaleTransition st = new ScaleTransition(Duration.millis(200), label);
        st.setFromX(1);
        st.setFromY(1);
        st.setToX(1.15);
        st.setToY(1.15);
        st.setAutoReverse(true);
        st.setCycleCount(2);
        st.play();
    }
}

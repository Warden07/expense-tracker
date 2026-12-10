package com.expense;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the actual JavaFX scene with an isolated ledger. */
class MainFXSmokeTest {
    @TempDir Path directory;
    @Test void sceneSupportsAddingFilteringAndEditing() throws Exception {
        System.setProperty("expense.dataFile", directory.resolve("expenses.csv").toString());
        Platform.startup(() -> Platform.setImplicitExit(false));
        FutureTask<Void> task = new FutureTask<>(() -> {
            Stage stage = new Stage();
            try {
                new MainFX().start(stage);
                var root = stage.getScene().getRoot();
                root.applyCss(); root.layout();
                TextField amount = root.lookupAll(".text-field").stream()
                        .filter(n -> n instanceof TextField &&
                                "Например, 1 250,50".equals(((TextField)n).getPromptText()))
                        .map(n -> (TextField)n).findFirst().orElseThrow();
                TextField search = root.lookupAll(".text-field").stream()
                        .filter(n -> n instanceof TextField &&
                                "Поиск по комментарию или категории".equals(((TextField)n).getPromptText()))
                        .map(n -> (TextField)n).findFirst().orElseThrow();
                TableView<?> table = (TableView<?>)root.lookup(".table-view");
                int before = table.getItems().size();
                amount.setText("123,45");
                click(root, "Добавить расход");
                assertEquals(before + 1, table.getItems().size());
                table.getSelectionModel().selectFirst();
                click(root, "Редактировать");
                amount.setText("234,56");
                click(root, "Сохранить изменения");
                assertEquals(before + 1, table.getItems().size());
                assertEquals(new java.math.BigDecimal("234.56"),
                        ((Expense)table.getItems().get(0)).getAmount());
                search.setText("запись-которой-нет");
                assertTrue(table.getItems().isEmpty());
                search.clear();
                assertEquals(before + 1, table.getItems().size());
                root.applyCss(); root.layout();
                WritableImage snapshot = stage.getScene().snapshot(null);
                BufferedImage image = new BufferedImage((int)snapshot.getWidth(),
                        (int)snapshot.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        image.setRGB(x, y, snapshot.getPixelReader().getArgb(x, y));
                    }
                }
                Files.createDirectories(Path.of("build/reports"));
                ImageIO.write(image, "png", Path.of("build/reports/ui-preview.png").toFile());
            } finally {
                stage.close();
            }
            return null;
        });
        Platform.runLater(task);
        try { task.get(45, TimeUnit.SECONDS); }
        finally { System.clearProperty("expense.dataFile"); }
    }
    private static void click(javafx.scene.Parent root, String text) {
        root.lookupAll(".button").stream().filter(n -> n instanceof Button &&
                text.equals(((Button)n).getText())).map(n -> (Button)n)
                .findFirst().orElseThrow().fire();
    }
}

package com.econovafx;

import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.service.ExportService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Smoke test for comprobantes.fxml.
 *
 * <p>The controller hands its root node to {@code ViewFactory} so the voucher
 * dialog can resolve an owner stage. That root is an {@code @FXML} field, and
 * when the FXML root carried no matching {@code fx:id} the field stayed null:
 * every click on "New Voucher" logged a warning and returned without showing
 * the form.
 */
@ExtendWith(TestDatabaseExtension.class)
class ComprobantesFxmlSmokeTest {

    @Test
    void comprobantesFxmlExposesItsRootNode() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<ComprobantesController> controllerRef = new AtomicReference<>();

        TransactionService transactionService = mock(TransactionService.class);
        AccountService accountService = mock(AccountService.class);
        ExportService exportService = mock(ExportService.class);
        when(transactionService.getTransactionsByDateRange(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        Runnable body = () -> {
            try {
                // Keep the toolkit alive after this test so later GUI tests can reuse it.
                Platform.setImplicitExit(false);
                FXMLLoader loader = new FXMLLoader(
                        ComprobantesFxmlSmokeTest.class.getResource("/fxml/comprobantes.fxml"));
                loader.setControllerFactory(cls ->
                        new ComprobantesController(transactionService, accountService, exportService));
                Parent root = loader.load();

                assertNotNull(root, "FXML root should not be null");
                ComprobantesController controller = loader.getController();
                controllerRef.set(controller);

                assertNotNull(controller.getRootNode(),
                        "the controller must expose the loaded root; without it the dialog owner stage is null");
                assertSame(root, controller.getRootNode(),
                        "getRootNode() should return the node the loader built");

                Stage stage = new Stage();
                stage.setScene(new Scene(root, 1200, 800));
                stage.show();

                assertNotNull(controller.getRootNode().getScene().getWindow(),
                        "the root must be attached to a window so the dialog can open");
                stage.close();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(30, TimeUnit.SECONDS), "the view should load within 30s");
        if (failure.get() != null) {
            throw new AssertionError("comprobantes.fxml failed to load", failure.get());
        }
        assertNotNull(controllerRef.get(), "the controller should be wired");
    }
}

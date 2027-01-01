package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.MainViewController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Regression guard for the vouchers filter bar.
 *
 * <p>The bar holds a date range, a status picker, a search field and two buttons
 * and needs roughly 1270px, while the workspace offers about 890px at the
 * default 1200px window. Laid out as one {@code HBox} every child was squeezed
 * to its minimum: the labels collapsed to an ellipsis ("Date:", "Status:" and
 * "Search:" all rendered as "...") and each date picker gave up a third of its
 * width. The bar is a {@code FlowPane} of four groups now - a label stays with
 * its control and the groups wrap - so no control is ever below its preferred
 * width.
 */
@ExtendWith(TestDatabaseExtension.class)
class FilterBarLayoutTest extends ApplicationTest {

    private static final String[] SCREEN_SHEETS = {
            "/css/main-styles.css",
            "/styles/sidebar.css",
            "/styles/dashboard.css"
    };

    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void disableMotion() {
        UiMotion.setReducedMotion(true);
    }

    @Test
    void theFilterBarWrapsInsteadOfTruncatingAtTheDefaultSize() throws Exception {
        Bar bar = showFilterBar();

        assertTrue(bar.squeezed().isEmpty(),
                "every filter control must keep its preferred width: " + bar.squeezed());
        assertTrue(bar.height() > 40,
                "the bar needs more width than the workspace offers, so it must wrap onto a "
                        + "second row instead of squeezing its controls; it is " + bar.height() + "px tall");
    }

    private record Bar(double height, List<String> squeezed) {
    }

    private Bar showFilterBar() throws Exception {
        Bar[] result = new Bar[1];
        Throwable[] failure = new Throwable[1];

        FxToolkit.setupFixture(() -> {
            try {
                MainViewController shell = new MainViewController(
                        mock(AccountService.class),
                        mock(TransactionService.class),
                        mock(UserService.class));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
                loader.setControllerFactory(type -> shell);
                Parent root = loader.load();

                Scene scene = new Scene(root, 1200, 800);
                StyleSheets.apply(scene, SCREEN_SHEETS);
                stage.setScene(scene);
                stage.show();

                StackPane contentArea = (StackPane) root.lookup("#contentArea");
                assertNotNull(contentArea, "main-view.fxml must keep its content area");
                contentArea.getChildren().setAll(loadVouchersPage());
                contentArea.getChildren().get(0).lookup("#loadingOverlay").setVisible(false);
                (contentArea.getChildren().get(0).lookup("#loadingOverlay")).setManaged(false);

                root.applyCss();
                root.layout();
                root.applyCss();
                root.layout();

                FlowPane bar = (FlowPane) root.lookup("#filterBar");
                assertNotNull(bar, "comprobantes.fxml must keep its filter bar");
                result[0] = new Bar(bar.getHeight(), squeezedChildren(bar));
            } catch (Throwable t) {
                failure[0] = t;
            }
        });

        if (failure[0] != null) {
            throw new AssertionError("the fixture failed: " + failure[0], failure[0]);
        }
        assertNotNull(result[0], "the fixture never ran on the JavaFX thread");
        return result[0];
    }

    /**
     * A group child narrower than its preferred width would ellipsize its text.
     * Only the groups' own children are measured: inside a control, skin nodes
     * (a combo's display pane, a table's virtual flow) size themselves and say
     * nothing about whether the filter text fits.
     */
    private static List<String> squeezedChildren(FlowPane bar) {
        List<String> squeezed = new ArrayList<>();
        for (Node group : bar.getChildren()) {
            for (Node child : ((Parent) group).getChildrenUnmodifiable()) {
                Region region = (Region) child;
                double pref = region.prefWidth(-1);
                if (region.getWidth() + 0.5 < pref) {
                    String text = child instanceof Labeled labeled ? " '" + labeled.getText() + "'" : "";
                    squeezed.add(child.getClass().getSimpleName() + text
                            + " is " + Math.round(region.getWidth()) + "px of " + Math.round(pref) + "px");
                }
            }
        }
        return squeezed;
    }

    private Parent loadVouchersPage() throws Exception {
        ComprobantesController controller = new ComprobantesController(
                mock(TransactionService.class),
                mock(AccountService.class),
                mock(ExportService.class));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comprobantes.fxml"));
        loader.setControllerFactory(type -> controller);
        return loader.load();
    }
}

package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.control.HowCountedPane;

/**
 * The acceptance class of group 9 (ui-polish): one assertion per cause shared by the audit's defects, so the polish is
 * not judged by eye only. Each task that closes a cause adds its case here.
 */
class UiPolishAcceptanceTest extends FxTestBase {

    @Override
    public void start(final Stage stage) {
        // No window is needed: the cases read nodes the toolkit builds.
    }

    // IF the progress fold lacked the shared fold class, THEN Modena's grey title gradient shows on it alone.
    @Test
    void fold_howProgressIsCounted_hasTheFlatFoldClass() {
        final HowCountedPane fold =
                ThemeTestSupport.onFx(() -> new HowCountedPane("how-counted", EnglishMessages.create()));

        assertThat(fold.getStyleClass()).contains("import-fold");
    }
}

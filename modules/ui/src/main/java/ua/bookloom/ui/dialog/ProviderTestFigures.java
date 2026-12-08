package ua.bookloom.ui.dialog;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.ui.state.TestDetail;

/** The figures between the request and the reply of {@link ProviderTestView}: one row of key and value each. */
@Slf4j
final class ProviderTestFigures {

    private static final double WIDTH = 300;
    private static final double ROW_SPACING = 8;

    private final VBox rows = new VBox();
    private final VBox pane = new VBox(6, rows);

    ProviderTestFigures() {
        rows.setId("test-metrics");
        pane.getStyleClass().add("test-pane");
        pane.setMinWidth(WIDTH);
        pane.setPrefWidth(WIDTH);
        pane.setMaxWidth(WIDTH);
    }

    Node node() {
        return pane;
    }

    void show(final List<TestDetail.Metric> metrics) {
        log.debug("showing {} figures", metrics.size());
        rows.getChildren().setAll(metrics.stream().map(ProviderTestFigures::row).toList());
    }

    // A figure's unit stays with its number: the value keeps its whole width and the key gives way.
    private static Node row(final TestDetail.Metric metric) {
        final Label key = new Label(metric.label());
        key.getStyleClass().add("kv-key");
        final Label value = new Label(metric.value());
        value.setId("test-metric-" + metric.name());
        value.getStyleClass().add("kv-value");
        value.setMinWidth(Region.USE_PREF_SIZE);
        final HBox row = new HBox(ROW_SPACING, key, value);
        row.getStyleClass().add("kv");
        return row;
    }
}

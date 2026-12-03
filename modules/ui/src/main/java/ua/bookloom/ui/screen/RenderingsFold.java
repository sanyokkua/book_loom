package ua.bookloom.ui.screen;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/**
 * The closed fold "Names and dialogue in the book" on Export (design D19): the report's summary under its title, and
 * inside the split rows and the rows without a rendering, most paragraphs first, each a link to Names &amp; style, then
 * the agreed rows on one line. It shows whatever the screen last read, so an edit made since the run is in it.
 */
@Slf4j
final class RenderingsFold extends TitledPane {

    private static final double ROW_SPACING = 6;
    private static final double HEADER_SPACING = 2;
    // The title's side padding and its arrow, which the header beside the arrow cannot use.
    private static final double TITLE_ROOM = 48;

    private final Messages messages;
    private final Consumer<String> open;
    private final Label summary = new Label();
    private final VBox rows = new VBox(ROW_SPACING);

    /**
     * Builds the fold, hidden until a report is shown.
     *
     * @param messages the catalogue the fold is worded from
     * @param open what a pressed row does with its glossary term
     */
    RenderingsFold(final Messages messages, final Consumer<String> open) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.open = Objects.requireNonNull(open, "open");
        setId("export-renderings");
        getStyleClass().addAll("import-fold", "renderings-fold");
        final Label title = new Label(messages.get(MessageKey.EXPORT_RENDERINGS));
        title.setId("export-renderings-title");
        title.getStyleClass().add("renderings-fold-title");
        Wrapped.wholeLines(title);
        title.setMaxWidth(Double.MAX_VALUE);
        summary.setId("export-renderings-summary");
        summary.getStyleClass().add("muted");
        Wrapped.wholeLines(summary);
        summary.setMaxWidth(Double.MAX_VALUE);
        // The title, then the summary on the lines under it, both from the leading edge: the summary is too long to
        // stand beside the title, and the fold's own centred text-over-graphic layout would centre the title over it.
        final VBox header = new VBox(HEADER_SPACING, title, summary);
        header.setMinWidth(0);
        // As wide as the fold allows, never as wide as its text: a wrapping line measured at its own width reads
        // one line short and is given a second, empty one.
        header.prefWidthProperty().bind(widthProperty().subtract(TITLE_ROOM));
        header.setMaxWidth(Region.USE_PREF_SIZE);
        setGraphic(header);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        // The header's width follows the fold's, so the fold may not take its least width from the header: it would
        // keep the first width it was given and push a narrower page sideways.
        setMinWidth(0);
        rows.setId("export-renderings-rows");
        setContent(rows);
        setExpanded(false);
        setAnimated(false);
        // Without this a page shorter than its parts would squash an open fold down to its title bar.
        setMinHeight(Region.USE_PREF_SIZE);
        Tips.installOnTitle(messages, this, MessageKey.EXPORT_RENDERINGS_TIP);
        expandedProperty().addListener((observed, was, now) -> log.debug("the renderings fold is open: {}", now));
        Visibility.show(this, false);
    }

    /**
     * Shows a report, or hides the fold when there is none.
     *
     * @param report the names and speech the screen last read, or null when the project holds no decided paragraph
     */
    void show(final @Nullable RenderingReport report) {
        Visibility.show(this, report != null);
        if (report == null) {
            log.debug("renderings fold hidden: no report");
            rows.getChildren().clear();
            return;
        }
        final String line = messages.get(
                MessageKey.EXPORT_RENDERINGS_SUMMARY,
                report.count(State.AGREED),
                report.count(State.SPLIT),
                report.count(State.NONE),
                report.dashParagraphs(),
                report.quoteParagraphs());
        summary.setText(line);
        setAccessibleText(messages.get(MessageKey.EXPORT_RENDERINGS) + ". " + line);
        final List<Row> needed = Stream.concat(byParagraphs(report, State.SPLIT), byParagraphs(report, State.NONE))
                .toList();
        rows.getChildren()
                .setAll(IntStream.range(0, needed.size())
                        .mapToObj(at -> rowLink(needed.get(at), at))
                        .toList());
        agreed(report).ifPresent(rows.getChildren()::add);
        log.debug(
                "renderings fold shows {} rows needing a decision of {}",
                needed.size(),
                report.rows().size());
    }

    private static Stream<Row> byParagraphs(final RenderingReport report, final State state) {
        return report.rows().stream()
                .filter(row -> row.state() == state)
                .sorted(Comparator.comparingInt(Row::paragraphs).reversed());
    }

    private Hyperlink rowLink(final Row row, final int at) {
        final Hyperlink link = Wrapped.wholeLines(new Hyperlink(rowText(row)));
        link.setMaxWidth(Double.MAX_VALUE);
        link.setId("export-renderings-row-" + at);
        Tips.install(
                messages,
                link,
                row.state() == State.NONE
                        ? MessageKey.EXPORT_RENDERINGS_ROW_NONE_TIP
                        : MessageKey.EXPORT_RENDERINGS_ROW_SPLIT_TIP);
        link.setOnAction(event -> {
            log.debug("a renderings row was pressed: state={} paragraphs={}", row.state(), row.paragraphs());
            log.trace("the pressed renderings row is {}", row.term());
            open.accept(row.term());
        });
        return link;
    }

    private String rowText(final Row row) {
        return switch (row.state()) {
            case SPLIT ->
                messages.get(
                        MessageKey.EXPORT_RENDERINGS_ROW_SPLIT,
                        row.term(),
                        row.renderings().stream()
                                .map(rendering -> messages.get(
                                        MessageKey.EXPORT_RENDERINGS_RENDERING, rendering.text(), rendering.count()))
                                .collect(Collectors.joining(" · ")));
            case NONE -> messages.get(MessageKey.EXPORT_RENDERINGS_ROW_NONE, row.term(), row.paragraphs());
            case AGREED -> row.term();
        };
    }

    private Optional<Node> agreed(final RenderingReport report) {
        final String terms = byParagraphs(report, State.AGREED).map(Row::term).collect(Collectors.joining(", "));
        if (terms.isEmpty()) {
            return Optional.empty();
        }
        final Label line = Wrapped.label(messages.get(MessageKey.EXPORT_RENDERINGS_AGREED, terms), "muted");
        line.setId("export-renderings-agreed");
        line.setMaxWidth(Double.MAX_VALUE);
        return Optional.of(line);
    }
}

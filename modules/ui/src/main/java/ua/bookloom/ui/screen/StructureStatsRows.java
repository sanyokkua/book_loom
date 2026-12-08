package ua.bookloom.ui.screen;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import ua.bookloom.api.document.BookStats;
import ua.bookloom.api.document.BookStats.Formatting;
import ua.bookloom.ui.control.SameWidth;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.StructureStatistics;

/**
 * The statistics that state what will be translated and what is carried through untouched, each value addressable as
 * {@code structure-stat-<row>}, as the counts of the import screen's facts card. The words are not among them because
 * the book details already show them.
 */
final class StructureStatsRows {

    private static final String STATS_VALUE = "stats-value";

    private static final double CODE_GAP = 8;

    private final Messages messages;
    private final NumberFormat numbers;
    private final VBox rows = new VBox();
    private final List<Label> keys = new ArrayList<>();

    StructureStatsRows(final Messages messages, final NumberFormat numbers) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.numbers = Objects.requireNonNull(numbers, "numbers");
    }

    /** The rows, to be put in a card the caller owns; call once per instance. */
    Node rows(final BookStats stats) {
        Objects.requireNonNull(stats, "stats");
        final StructureStatistics figures = new StructureStatistics(stats);
        row("segments", MessageKey.STRUCTURE_STAT_SEGMENTS, numbers.format(stats.segments()), "stats-value-strong");
        row("images", MessageKey.STRUCTURE_STAT_IMAGES, numbers.format(stats.images()), STATS_VALUE);
        codeRow(stats);
        row("fonts", MessageKey.STRUCTURE_STAT_FONTS, numbers.format(stats.fonts()), STATS_VALUE);
        row("verse", MessageKey.STRUCTURE_STAT_VERSE, verse(stats.verseLines()), STATS_VALUE);
        row(
                "notes",
                MessageKey.STRUCTURE_STAT_NOTES,
                numbers.format(stats.footnotes()) + " · " + numbers.format(stats.tables()),
                STATS_VALUE);
        row("formatting", MessageKey.STRUCTURE_STAT_FORMATTING, formatting(figures.protectedFormatting()), STATS_VALUE);
        // A key longer than the column's minimum would push its value out of line, so every key takes the widest one's.
        SameWidth.align(keys);
        return rows;
    }

    private void row(final String name, final MessageKey caption, final String value, final String valueClass) {
        add(name, caption, valueLabel(name, value, valueClass));
    }

    private Label valueLabel(final String name, final String value, final String valueClass) {
        final Label shown = new Label(value);
        shown.setId("structure-stat-" + name);
        shown.setWrapText(true);
        shown.getStyleClass().addAll("kv-value", valueClass);
        return shown;
    }

    private void add(final String name, final MessageKey caption, final Node value) {
        final Node row = ImportViews.keyValueNode("structure-stat-row-" + name, messages.get(caption), value);
        keys.add((Label) ((Pane) row).getChildren().get(0));
        if (caption == MessageKey.STRUCTURE_STAT_SEGMENTS) {
            final Node key = ((Pane) row).getChildren().get(0);
            Tips.install(messages, key, MessageKey.TRANSLATING_STRIP_DONE_TIP);
            Tips.install(messages, value, MessageKey.TRANSLATING_STRIP_DONE_TIP);
        }
        rows.getChildren().add(row);
    }

    // The note sits beside the code count in the same row, so the row keeps the height of the others.
    private void codeRow(final BookStats stats) {
        final Label note = new Label(messages.get(MessageKey.STRUCTURE_STAT_CODE_NOTE));
        note.setId("structure-stat-codeNote");
        note.setWrapText(true);
        note.getStyleClass().addAll("chip", "chip-neutral");
        final Label count = valueLabel("code", numbers.format(stats.codeBlocks()), STATS_VALUE);
        add("code", MessageKey.STRUCTURE_STAT_CODE, new FlowPane(CODE_GAP, 0, count, note));
    }

    private String verse(final int lines) {
        return lines == 0 ? messages.get(MessageKey.STRUCTURE_STAT_NONE) : numbers.format(lines);
    }

    private String formatting(final List<Formatting> kinds) {
        if (kinds.isEmpty()) {
            return messages.get(MessageKey.STRUCTURE_STAT_NONE);
        }
        final String names = kinds.stream().map(this::nameOf).collect(Collectors.joining(", "));
        return messages.get(MessageKey.STRUCTURE_STAT_FORMATTING_VALUE, names);
    }

    private String nameOf(final Formatting kind) {
        return messages.get(
                switch (kind) {
                    case ITALICS -> MessageKey.STRUCTURE_FORMAT_ITALICS;
                    case BOLD -> MessageKey.STRUCTURE_FORMAT_BOLD;
                    case LINKS -> MessageKey.STRUCTURE_FORMAT_LINKS;
                    case QUOTES -> MessageKey.STRUCTURE_FORMAT_QUOTES;
                    case CODE -> MessageKey.STRUCTURE_FORMAT_CODE;
                    case LINE_BREAKS -> MessageKey.STRUCTURE_FORMAT_LINE_BREAKS;
                    case OTHER -> MessageKey.STRUCTURE_FORMAT_OTHER;
                });
    }
}

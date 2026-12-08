package ua.bookloom.ui.screen;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.controlsfx.control.ToggleSwitch;
import ua.bookloom.api.project.AlsoTranslate;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.BookBriefViewModel;

/** The Also translate card: one switch for each kind of auxiliary text. */
final class BriefAlsoCard {

    private static final double FIELD_SPACING = 5;

    private final ToggleSwitch navigation;
    private final ToggleSwitch alt;
    private final ToggleSwitch metadata;
    private final ToggleSwitch frontmatter;
    private final Node node;
    private final Messages messages;
    // True while a value from the view model is written into a switch, so it is not handed back as a person's choice.
    private boolean applying;

    BriefAlsoCard(final BookBriefViewModel viewModel, final Messages messages) {
        this.messages = messages;
        final FormGrid grid = new FormGrid();
        this.navigation = row(grid, "brief-aux-nav", MessageKey.BRIEF_AUX_NAV, MessageKey.BRIEF_AUX_NAV_TIP, viewModel);
        this.alt = row(grid, "brief-aux-alt", MessageKey.BRIEF_AUX_ALT, MessageKey.BRIEF_AUX_ALT_TIP, viewModel);
        this.metadata = row(
                grid,
                "brief-aux-metadata",
                MessageKey.BRIEF_AUX_METADATA,
                MessageKey.BRIEF_AUX_METADATA_TIP,
                viewModel);
        this.frontmatter = toggle("brief-aux-frontmatter", viewModel);
        final Label hint = BriefCards.hint(messages, MessageKey.BRIEF_AUX_FRONTMATTER_HINT);
        // shortcut: the label stays at the row's top beside the switch until FormGrid centres a label on its first
        // control (task 9.13); the hint below the switch is what keeps the row's control a box.
        name(
                grid.row(messages.get(MessageKey.BRIEF_AUX_FRONTMATTER), new VBox(FIELD_SPACING, frontmatter, hint)),
                frontmatter,
                MessageKey.BRIEF_AUX_FRONTMATTER_TIP);
        this.node = BriefCards.card("brief-aux-card", messages, MessageKey.BRIEF_CARD_ALSO, grid);
    }

    Node node() {
        return node;
    }

    void show(final BookBrief brief) {
        final AlsoTranslate wanted = brief.alsoTranslate();
        applying = true;
        try {
            navigation.setSelected(wanted.navigationLabels());
            alt.setSelected(wanted.altText());
            metadata.setSelected(wanted.metadata());
            frontmatter.setSelected(wanted.frontmatter());
        } finally {
            applying = false;
        }
    }

    private ToggleSwitch row(
            final FormGrid grid,
            final String id,
            final MessageKey label,
            final MessageKey tip,
            final BookBriefViewModel viewModel) {
        final ToggleSwitch toggle = toggle(id, viewModel);
        name(grid.row(messages.get(label), toggle), toggle, tip);
        return toggle;
    }

    private ToggleSwitch toggle(final String id, final BookBriefViewModel viewModel) {
        final ToggleSwitch toggle = new ToggleSwitch();
        toggle.setId(id);
        toggle.selectedProperty().addListener((observed, was, now) -> switched(viewModel));
        return toggle;
    }

    // The label names the switch for the eye and the screen reader, carries the tip, and shares the switch's hit
    // target, so the switch itself has no text of its own; both carry the tip, as every control must.
    private void name(final FormGrid.Row row, final ToggleSwitch toggle, final MessageKey tip) {
        final Label label = row.label();
        label.setId(toggle.getId() + "-label");
        label.setLabelFor(toggle);
        label.setOnMouseClicked(event -> {
            if (!toggle.isDisabled()) {
                toggle.setSelected(!toggle.isSelected());
            }
        });
        Tips.install(messages, label, tip);
        Tips.install(messages, toggle, tip);
        toggle.setAccessibleText(label.getText());
        toggle.setAccessibleHelp(messages.get(tip));
    }

    private void switched(final BookBriefViewModel viewModel) {
        if (!applying) {
            viewModel.setAlsoTranslate(new AlsoTranslate(
                    navigation.isSelected(), alt.isSelected(), metadata.isSelected(), frontmatter.isSelected()));
        }
    }
}

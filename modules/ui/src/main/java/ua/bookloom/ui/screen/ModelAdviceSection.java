package ua.bookloom.ui.screen;

import java.util.Optional;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.value.ObservableValue;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.AdviceFollow;
import ua.bookloom.ui.state.AdviceReading;
import ua.bookloom.ui.state.ModelAdviceLines;
import ua.bookloom.ui.state.ModelAdviceSources;

/**
 * What BookLoom says about a model from its shipped knowledge: how the name was read, what its quant means, what its
 * maker declares for the open project's languages, the licence note and the thinking hint; and, as a separate foot,
 * the date of that knowledge. Advice only: no line changes a setting or blocks anything.
 */
final class ModelAdviceSection {

    private final VBox top;
    private final Label foot;
    // The reading is held weakly by what it observes; this field keeps it as long as the section lives.
    private final ObjectBinding<@Nullable AdviceReading> reading;

    ModelAdviceSection(
            final ModelAdviceSources sources,
            final ObservableValue<@Nullable ModelSelection> chosen,
            final Messages messages) {
        final ModelAdviceLines lines = new ModelAdviceLines(messages, sources.names());
        this.reading = AdviceFollow.of(
                sources.reader(), sources.current(), () -> Optional.ofNullable(chosen.getValue()), chosen);
        this.top = new VBox(
                4,
                AdviceLabels.plain("models-identity-line", reading, lines::identity),
                AdviceLabels.plain("models-quant-line", reading, said -> lines.quant(said, false)),
                AdviceLabels.plain("models-languages-line", reading, said -> Optional.of(lines.languages(said))),
                AdviceLabels.plain("models-licence-line", reading, lines::licence),
                AdviceLabels.plain("models-thinking-hint", reading, lines::thinking));
        top.setId("models-advice");
        this.foot = AdviceLabels.plain("models-facts-date", reading, lines::factsDate);
    }

    VBox node() {
        return top;
    }

    Label foot() {
        return foot;
    }
}

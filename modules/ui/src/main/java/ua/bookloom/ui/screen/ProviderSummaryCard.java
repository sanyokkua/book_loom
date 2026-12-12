package ua.bookloom.ui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.collections.WeakListChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.llm.StageStatus;
import ua.bookloom.api.llm.VerificationStage;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.dialog.ProviderTestDialog;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ActivityKind;
import ua.bookloom.ui.state.BlockedWords;
import ua.bookloom.ui.state.CheckSentences;
import ua.bookloom.ui.state.ProviderForm;
import ua.bookloom.ui.state.ProviderTest;
import ua.bookloom.ui.state.SettingsViewModel;
import ua.bookloom.ui.state.StageChip;

/**
 * The card at the top of the Providers form: whose model this is, what the last check found, and the two things a
 * person usually wants next. Its words are computed from the view model on each change, so it can never disagree with
 * the form below it. Its tone follows the same verdict as its title: neutral until a test passed, the success tone
 * after one passed, the danger tone after one failed (S-10).
 */
@Slf4j
final class ProviderSummaryCard {

    private static final String BAD = "summary-card-bad";
    private static final String OK = "summary-card-ok";

    private final SettingsViewModel viewModel;
    private final Messages messages;
    private final VBox box = new VBox(8);
    private final Label title = new Label();
    private final Label line = new Label();
    private final Label reason = new Label();
    private final ListChangeListener<StageChip> onStages = change -> markState();

    ProviderSummaryCard(
            final SettingsViewModel viewModel,
            final ProviderForm form,
            final Messages messages,
            final ProviderTestDialog dialog) {
        this.viewModel = Objects.requireNonNull(viewModel, "viewModel");
        this.messages = Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(form, "form");
        box.setId("settings-summary");
        box.getStyleClass().add("summary-card");
        title.setId("settings-summary-title");
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        line.setId("settings-summary-line");
        line.getStyleClass().add("muted");
        line.setWrapText(true);
        bindWords();
        box.getChildren().addAll(title, line, new HBox(8, test(dialog), changeModel(form)), reason);
        Visibility.bind(box, viewModel.adding().not());
        viewModel.tests().stages().addListener(new WeakListChangeListener<>(onStages));
        markState();
    }

    VBox node() {
        return box;
    }

    private void bindWords() {
        title.textProperty()
                .bind(Bindings.createStringBinding(
                        this::titleText,
                        viewModel.editedProviderId(),
                        viewModel.selectedProviderId(),
                        viewModel.draftModel(),
                        viewModel.model(),
                        viewModel.providers(),
                        viewModel.tests().stages()));
        line.textProperty()
                .bind(Bindings.createStringBinding(
                        this::lineText,
                        viewModel.modelListing().offered(),
                        viewModel.tests().stages()));
        Visibility.bind(
                line, Bindings.createBooleanBinding(() -> !line.getText().isEmpty(), line.textProperty()));
        bindReason();
    }

    // A disabled button shows no tooltip, so the other model work that holds Test is named in a visible line.
    private void bindReason() {
        reason.setId("settings-summary-reason");
        reason.getStyleClass().add("hint");
        reason.setWrapText(true);
        reason.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> {
                            final ActivityKind blocker =
                                    viewModel.tests().blockedBy().get();
                            return blocker == null
                                    ? ""
                                    : BlockedWords.in(messages, blocker, ActivityKind.PROVIDER_INFERENCE_TEST);
                        },
                        viewModel.tests().blockedBy()));
        Visibility.bind(reason, reason.textProperty().isNotEmpty());
    }

    private Button test(final ProviderTestDialog dialog) {
        final Button test = new Button(messages.get(MessageKey.SETTINGS_SUMMARY_TEST));
        test.setId("settings-summary-test");
        test.getStyleClass().add("btn-primary");
        Tips.install(messages, test, MessageKey.SETTINGS_SUMMARY_TEST_TIP);
        test.disableProperty().bind(Bindings.not(viewModel.tests().available(ProviderTest.INFERENCE)));
        test.setOnAction(event -> {
            if (viewModel.tests().run(ProviderTest.INFERENCE)) {
                dialog.open(VerificationStage.INFERENCE);
            }
        });
        return test;
    }

    private Button changeModel(final ProviderForm form) {
        final Button change = new Button(messages.get(MessageKey.SETTINGS_SUMMARY_CHANGE_MODEL));
        change.setId("settings-summary-change-model");
        change.getStyleClass().add("btn-secondary");
        Tips.install(messages, change, MessageKey.SETTINGS_SUMMARY_CHANGE_MODEL_TIP);
        change.setOnAction(event -> form.openFoldAt(ProviderForm.Spot.MODEL));
        return change;
    }

    private String titleText() {
        final String edited = viewModel.editedProviderId().get();
        final boolean inUse = edited.equals(viewModel.selectedProviderId().get());
        // The provider in use shows the model that is saved; another provider shows what is being typed for it.
        final String typed =
                (inUse ? viewModel.model() : viewModel.draftModel()).get().strip();
        final String model = typed.isEmpty() ? messages.get(MessageKey.SETTINGS_SUMMARY_NO_MODEL) : typed;
        final String head = messages.get(
                inUse ? MessageKey.SETTINGS_SUMMARY_CURRENT : MessageKey.SETTINGS_SUMMARY_OTHER,
                viewModel.providerName(edited),
                model);
        return verdict().map(word -> head + " " + word).orElse(head);
    }

    private Optional<String> verdict() {
        final List<StageChip> stages = viewModel.tests().stages();
        if (stages.stream().anyMatch(chip -> chip.status() == StageStatus.FAILED)) {
            return Optional.of(messages.get(MessageKey.SETTINGS_SUMMARY_FAILED));
        }
        return inference()
                .filter(chip -> chip.status() == StageStatus.PASSED)
                .map(chip -> messages.get(MessageKey.SETTINGS_SUMMARY_READY));
    }

    private Optional<StageChip> inference() {
        return viewModel.tests().stages().stream()
                .filter(chip -> chip.stage() == VerificationStage.INFERENCE)
                .findFirst();
    }

    private String lineText() {
        final List<String> parts = new ArrayList<>();
        inference()
                .filter(chip -> chip.status() == StageStatus.PASSED && chip.elapsed() != null)
                .ifPresent(chip -> parts.add(messages.get(
                        MessageKey.SETTINGS_SUMMARY_SPEED,
                        CheckSentences.durationText(messages, Objects.requireNonNull(chip.elapsed())))));
        final int offered = viewModel.modelListing().offered().size();
        if (offered > 0) {
            parts.add(messages.get(MessageKey.SETTINGS_SUMMARY_MODELS, offered));
        }
        return String.join(" · ", parts);
    }

    private void markState() {
        final boolean failed =
                viewModel.tests().stages().stream().anyMatch(chip -> chip.status() == StageStatus.FAILED);
        final boolean passed = !failed
                && inference()
                        .filter(chip -> chip.status() == StageStatus.PASSED)
                        .isPresent();
        log.debug("summary card tone: failed {}, passed {}", failed, passed);
        box.getStyleClass().removeAll(BAD, OK);
        if (failed) {
            box.getStyleClass().add(BAD);
        } else if (passed) {
            box.getStyleClass().add(OK);
        }
    }
}

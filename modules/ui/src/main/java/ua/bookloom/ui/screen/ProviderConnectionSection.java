package ua.bookloom.ui.screen;

import java.util.List;
import java.util.function.Function;
import javafx.scene.Node;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ProviderDraft;
import ua.bookloom.ui.state.ProviderEngine;
import ua.bookloom.ui.state.ProviderForm;

/** All the aligned rows of the connection details: identity and sign-in, endpoints, the model, and the two timeouts. */
final class ProviderConnectionSection {

    private final FormGrid grid = new FormGrid();
    private final ProviderIdentityFields identity;
    private final ProviderEndpointFields endpoints;
    private final DraftText connect;
    private final DraftText request;

    /** {@code modelCell} is the model entry with what is said under it, placed as the Model row after the endpoints. */
    ProviderConnectionSection(
            final ProviderForm form, final ProviderEngine engine, final Messages messages, final Node modelCell) {
        identity = new ProviderIdentityFields(form, messages, grid);
        endpoints = new ProviderEndpointFields(form, engine, messages, grid);
        connect = new DraftText(
                form,
                messages,
                "settings-form-connect-timeout",
                "w-num",
                MessageKey.SETTINGS_FORM_CONNECT_TIMEOUT_TIP,
                ProviderDraft::connectSeconds,
                ProviderDraft::withConnectSeconds);
        request = new DraftText(
                form,
                messages,
                "settings-form-request-timeout",
                "w-num",
                MessageKey.SETTINGS_FORM_REQUEST_TIMEOUT_TIP,
                ProviderDraft::requestSeconds,
                ProviderDraft::withRequestSeconds);
        grid.row(messages.get(MessageKey.SETTINGS_FORM_MODEL), modelCell);
        grid.row(messages.get(MessageKey.SETTINGS_FORM_CONNECT_TIMEOUT), connect.cell());
        grid.row(messages.get(MessageKey.SETTINGS_FORM_REQUEST_TIMEOUT), request.cell());
    }

    Node node() {
        return grid;
    }

    /** Shows the draft: texts, picks, and which rows apply to this kind and sign-in. */
    void show(final ProviderDraft draft) {
        identity.show(draft);
        endpoints.show(draft);
        connect.show(draft);
        request.show(draft);
    }

    void showCredential(final ProviderDraft.CredentialStatus status) {
        identity.showCredential(status);
    }

    /** Shows each field's first finding under it; {@code errorOf} answers an empty text for a field that is fine. */
    void showErrors(final Function<ProviderDraft.Field, String> errorOf) {
        identity.showErrors(errorOf);
        endpoints.showErrors(errorOf);
        connect.showError(errorOf.apply(ProviderDraft.Field.CONNECT_TIMEOUT));
        request.showError(errorOf.apply(ProviderDraft.Field.REQUEST_TIMEOUT));
    }

    void showAdvice(final List<ProviderDraft.FormFinding> findings) {
        endpoints.showAdvice(findings);
    }
}

package ua.bookloom.ui.state;

import ua.bookloom.ui.i18n.MessageKey;

/** A model or scan operation of the names and style screen whose result the person is shown. */
public enum ChangeOperation {
    /** The glossary's model scan for names. */
    NAME_SCAN(MessageKey.RESULTS_OP_NAME_SCAN),
    /** The glossary's review with the model. */
    NAME_REVIEW(MessageKey.RESULTS_OP_NAME_REVIEW),
    /** The glossary's translate-only action: a suggested target for each row that has none. */
    NAME_TRANSLATE(MessageKey.RESULTS_OP_NAME_TRANSLATE),
    /** The one autonomous pass that prepares the names; its results hold a Names section. */
    AUTO_NAMES(MessageKey.RESULTS_OP_AUTO_NAMES),
    /** "Confirm suggested genders": every suggested character gender became the person's; no model is asked. */
    CONFIRM_GENDERS(MessageKey.RESULTS_OP_CONFIRM_GENDERS),
    /** Accept all: the suggested targets that pass the target language's checks became the person's; no model. */
    ACCEPT_TARGETS(MessageKey.RESULTS_OP_ACCEPT_TARGETS);

    private final MessageKey label;

    ChangeOperation(final MessageKey label) {
        this.label = label;
    }

    /**
     * The operation's name as the results dialog heads itself with it.
     *
     * @return the catalogue key of the name
     */
    public MessageKey label() {
        return label;
    }

    /**
     * Whether the results list a section heading, as the automatic pass's do.
     *
     * @return {@code true} for the automatic pass, {@code false} for the others
     */
    public boolean isSectioned() {
        return this == AUTO_NAMES;
    }
}

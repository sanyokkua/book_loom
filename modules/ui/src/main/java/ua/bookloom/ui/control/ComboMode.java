package ua.bookloom.ui.control;

/** How a {@link SearchableCombo} settles typed text, fixed by the factory that built the box. */
enum ComboMode {
    STRICT(Source.LIST),
    FREE_TEXT(Source.FREE_TEXT),
    PARSED(Source.PARSER);

    private final Source typed;

    ComboMode(final Source typed) {
        this.typed = typed;
    }

    /** Where a value settled from typed text comes from in this mode, for the log. */
    Source typed() {
        return typed;
    }

    /** Where a committed value came from; only the log reads it. */
    enum Source {
        LIST,
        CLICK,
        KEY,
        FREE_TEXT,
        PARSER,
        PROGRAM
    }
}

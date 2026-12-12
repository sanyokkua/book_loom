package ua.bookloom.ui.state;

import ua.bookloom.ui.i18n.MessageKey;

/** The table of Names &amp; style a row of an operation's results belongs to; the glossary is the only one. */
public enum ChangeSection {
    /** A row of the glossary. */
    NAMES(MessageKey.RESULTS_SECTION_NAMES);

    private final MessageKey heading;

    ChangeSection(final MessageKey heading) {
        this.heading = heading;
    }

    /**
     * The words of the section's heading in a sectioned list.
     *
     * @return the catalogue key, whose argument is the number of rows in the section
     */
    public MessageKey heading() {
        return heading;
    }
}

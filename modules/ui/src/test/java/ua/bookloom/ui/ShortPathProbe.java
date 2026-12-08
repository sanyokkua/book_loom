package ua.bookloom.ui;

/** Reads a path label as a person does: the break hints of {@code ShortPath.displayText()} are not words. */
public final class ShortPathProbe {

    private ShortPathProbe() {}

    public static String plain(final String displayText) {
        return displayText.replace("\u200B", "").replace('\u00A0', ' ');
    }
}

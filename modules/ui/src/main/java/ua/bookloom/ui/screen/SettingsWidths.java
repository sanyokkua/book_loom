package ua.bookloom.ui.screen;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** The one outer width of every Settings tab: the Providers tab's list, its gap and its form card. */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SettingsWidths {

    /** The 860 px card of the single-card tabs, which the FXML files write as {@code maxWidth}. */
    static final double CARD = 860;

    private static final double LIST = 240;
    private static final double GAP = 14;

    // The Providers tab at the regular and wide classes; the two-card tabs stop here and settings.fxml writes it as
    // the subtitle's maxWidth, so every tab ends where Providers ends.
    static final double OUTER = LIST + GAP + CARD;
}

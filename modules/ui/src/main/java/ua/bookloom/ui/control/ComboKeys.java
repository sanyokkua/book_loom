package ua.bookloom.ui.control;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import javafx.scene.control.ComboBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * The keys of a {@link SearchableCombo}: Down opens the whole list or moves the highlight, Up moves it back, Enter
 * chooses and Escape cancels. The box supplies what each key does; this class decides which key event counts.
 */
@Slf4j
final class ComboKeys {

    private final ComboBox<?> combo;
    private final ComboMode mode;
    private final BooleanSupplier openWhole;
    private final IntConsumer moveHighlight;
    private final BooleanSupplier enter;
    private final BooleanSupplier escape;
    private @Nullable KeyCode handledPress;

    /**
     * @param combo the box whose keys these are
     * @param mode the box's mode, for the log
     * @param openWhole opens the list on a closed box; answers whether the key was handled
     * @param moveHighlight moves the open list's highlight by the given rows
     * @param enter chooses; answers whether the key was handled
     * @param escape cancels; answers whether there was anything to cancel
     */
    ComboKeys(
            final ComboBox<?> combo,
            final ComboMode mode,
            final BooleanSupplier openWhole,
            final IntConsumer moveHighlight,
            final BooleanSupplier enter,
            final BooleanSupplier escape) {
        this.combo = Objects.requireNonNull(combo, "combo");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.openWhole = Objects.requireNonNull(openWhole, "openWhole");
        this.moveHighlight = Objects.requireNonNull(moveHighlight, "moveHighlight");
        this.enter = Objects.requireNonNull(enter, "enter");
        this.escape = Objects.requireNonNull(escape, "escape");
    }

    /** Puts the key filters on the box. */
    void install() {
        combo.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (isOwnCopy(event) && key(event)) {
                event.consume();
            }
        });
        combo.addEventFilter(KeyEvent.KEY_RELEASED, this::released);
    }

    // The skin's filter re-fires every key but Enter and Escape at the editor, whatever this filter did with the
    // original, so those keys are handled on the editor's copy only: never twice, never on a popup opened in between.
    private boolean isOwnCopy(final KeyEvent event) {
        final KeyCode code = event.getCode();
        return combo.getEditor().equals(event.getTarget()) || code == KeyCode.ENTER || code == KeyCode.ESCAPE;
    }

    /**
     * Acts on a pressed key, from the box or from its open list.
     *
     * @return {@code true} if the key was handled and must be consumed, {@code false} otherwise
     */
    boolean key(final KeyEvent event) {
        final KeyCode code = event.getCode();
        final boolean handled =
                switch (code) {
                    case DOWN -> down(event.isAltDown());
                    case UP -> up();
                    case ENTER -> enter.getAsBoolean();
                    case ESCAPE -> escape.getAsBoolean();
                    default -> false;
                };
        if (handled) {
            log.debug("search combo {} handled {} (list open {})", mode, code, combo.isShowing());
            handledPress = code;
        }
        return handled;
    }

    // The skin would act on the release of a key handled on its press: Enter's release rewrites the editor.
    private void released(final KeyEvent event) {
        if (event.getCode() == handledPress) {
            handledPress = null;
            event.consume();
        }
    }

    private boolean down(final boolean alt) {
        if (!combo.isShowing()) {
            return openWhole.getAsBoolean();
        }
        if (!alt) {
            moveHighlight.accept(1);
        }
        return true;
    }

    private boolean up() {
        if (!combo.isShowing()) {
            return false;
        }
        moveHighlight.accept(-1);
        return true;
    }
}

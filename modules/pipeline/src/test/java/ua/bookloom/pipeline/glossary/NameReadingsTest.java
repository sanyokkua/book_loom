package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.pipeline.glossary.TermReading.Reading;
import ua.bookloom.pipeline.index.Mention;
import ua.bookloom.pipeline.index.Window;

/**
 * A name whose meaning the book explains or plays on: the reading names the window that explains it, and only a window
 * the call showed counts. Nobody is asked about such a name; its meaning stays a note. All names are invented.
 */
class NameReadingsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String EXPLAINS = "They called the village Brightwater for the bright water of its stream.";
    private static final String PLAIN = "Brightwater locked the gate and went home.";

    private static Window window(final String text) {
        final int start = text.indexOf("Brightwater");
        final int end = start + "Brightwater".length();
        return new Window(new Mention("Brightwater", 0, start, end, 0, true), 0, 0, text, start, end);
    }

    private static Reading reading(final int explainsName) {
        final String reply = "{\"windows\":[],\"speaking\":true,\"brand\":false,\"explainsName\":" + explainsName + "}";
        return TermReadingReplies.read(MAPPER, reply, "Brightwater", List.of(window(PLAIN), window(EXPLAINS)), "en");
    }

    @Test
    void reading_explainsName_namesTheWindowThatExplainsIt() {
        final Reading read = reading(2);

        assertThat(read.explainsName()).isTrue();
        assertThat(read.explanation()).isEqualTo(EXPLAINS);
    }

    // 0 is "no window"; a number the call never showed is no evidence.
    @ParameterizedTest
    @CsvSource({"0", "3", "-1"})
    void reading_explainsNameOutsideTheShownWindows_isNone(final int number) {
        assertThat(reading(number).explainsName()).isFalse();
    }
}

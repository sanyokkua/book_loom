package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatRole;

class PlainAskTest {

    // Proves the control arm sends the paragraph's display text alone, as one user message, with no format.
    @Test
    void request_paragraphWithMarks_sendsDisplayTextAndNoSystemMessage() {
        final ChatRequest request = PlainAsk.request("en", "uk", "He ⟦g0⟧never⟦g1⟧ came.");

        assertThat(request.messages())
                .containsExactly(new ChatMessage(
                        ChatRole.USER,
                        "Translate the following text from English into Ukrainian. Reply with the translation"
                                + " only.\n\nHe never came."));
        assertThat(request.temperature()).isEqualTo(0.2);
        assertThat(request.responseFormat()).isNull();
    }
}

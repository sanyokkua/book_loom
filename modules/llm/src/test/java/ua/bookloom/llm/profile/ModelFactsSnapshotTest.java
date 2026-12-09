package ua.bookloom.llm.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The recorded model-facts snapshot of 2026-10-28. */
class ModelFactsSnapshotTest {

    private static JsonNode snapshot;

    @BeforeAll
    static void load() throws IOException {
        try (InputStream in =
                ModelFactsSnapshotTest.class.getResourceAsStream("/ua/bookloom/llm/facts/model-facts-snapshot.json")) {
            snapshot = new ObjectMapper().readTree(in);
        }
    }

    @Test
    void snapshot_namesItsSource() {
        assertThat(snapshot.path("_source").asText()).contains("2026-10-28").contains("engine-local-snapshot");
    }
}

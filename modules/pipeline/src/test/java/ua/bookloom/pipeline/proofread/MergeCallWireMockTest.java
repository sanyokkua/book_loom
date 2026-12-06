package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ModelWindow;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.MergeCalls;
import ua.bookloom.pipeline.TestDocuments;
import ua.bookloom.pipeline.WireMockProvider;
import ua.bookloom.pipeline.dial.DialParameters;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.prompt.Reseed;
import ua.bookloom.pipeline.run.RunSettings;

/**
 * The merge at Max at the HTTP seam, both dialects (design D22): the two extra drafts of a marked paragraph go out as
 * the app's own draft request at temperatures 0.2 and 0.4 with two new seeds, and the merge call at 0.2 with the
 * draft's batch schema. Invented ru→uk lines.
 */
class MergeCallWireMockTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String REPLY =
            "{\"items\":[{\"id\":\"1\",\"target\":\"Мирена кивнула й сказала, що ключ у Тарна.\"}]}";

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void mergeCall_letBookLoomChoose_sendsTemperature02(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> REPLY);
            final Merging merging = merging(provider);

            final Result<Optional<String>> merged = merging.calls()
                    .merge(
                            merging.focus(),
                            List.of(),
                            List.of(
                                    "Мирена кивнула й сказала, що ключ у Тарна.",
                                    "Мирена кивнула і мовила, що ключ має Тарн.",
                                    "Мирена хитнула головою: ключ у Тарна."));

            assertThat(merged.data()).hasValue("Мирена кивнула й сказала, що ключ у Тарна.");
            assertThat(provider.chatBodies())
                    .singleElement()
                    .satisfies(body -> assertThat(body)
                            .contains("\"temperature\":0.2", "\"required\":[\"id\",\"target\"]")
                            .contains("1. Мирена кивнула й сказала", "2. Мирена кивнула і мовила", "3. Мирена хитнула")
                            .doesNotContain("\"seed\""));
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void extraDrafts_ofAMerge_carryDifferentSeedsAnd02And04(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> REPLY);
            final Merging merging = merging(provider);

            final List<Result<DraftOutcome>> drafts = Reseed.MERGE_DRAFTS.stream()
                    .map(reseed -> merging.calls()
                            .extraDraft(merging.focus(), "ch02.md", id -> Result.ok(Optional.empty()), reseed))
                    .toList();

            assertThat(drafts).allSatisfy(draft -> assertThat(draft.data()).isInstanceOf(DraftOutcome.Drafted.class));
            assertThat(provider.chatBodies()).hasSize(2);
            assertThat(provider.chatBodies().get(0))
                    .contains("\"temperature\":0.2", "\"seed\":32749")
                    .doesNotContain("\"seed\":8191", "\"seed\":16381");
            assertThat(provider.chatBodies().get(1))
                    .contains("\"temperature\":0.4", "\"seed\":65521")
                    .doesNotContain("\"seed\":8191", "\"seed\":16381");
        }
    }

    /** The merge calls of a run over the invented chapter and the paragraph they are about. */
    private record Merging(MergeCalls calls, Segment focus) {}

    private static Merging merging(final WireMockProvider provider) {
        final Document document = ProofreadFixtures.chapter(
                "ch02.md", ProofreadFixtures.lines(16, "14", "Мирена кивнула и сказала, что ключ у Тарна."));
        final BookBrief brief = ProofreadFixtures.brief("ru", "uk");
        final ChatModel model = provider.model(TIMEOUT, ignored -> {});
        final Injector injector = Guice.createInjector(new InMemoryPersistenceModule(), new DocumentModule());
        final RunSettings settings = new RunSettings(
                ProofreadFixtures.PROJECT,
                ReviewMode.UNATTENDED,
                DialParameters.of(QualityDial.MAX),
                ProofreadFixtures.frame(brief),
                brief.names(),
                ModelWindow.DEFAULT_WINDOW);
        final MergeCalls calls = new MergeCalls(
                ProofreadFixtures.calls(model, event -> {}),
                ProofreadFixtures.planner(ProofreadFixtures.TEMPLATES, document, brief, model),
                new ObjectMapper(),
                GateFunction.of(TestDocuments.documents(), document.format()),
                document.format(),
                injector.getInstance(SentenceSplitter.class),
                injector.getInstance(GlossaryRepository.class),
                settings);
        return new Merging(calls, document.units().getFirst().segments().get(14));
    }
}

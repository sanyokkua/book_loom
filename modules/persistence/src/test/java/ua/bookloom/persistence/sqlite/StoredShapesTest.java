package ua.bookloom.persistence.sqlite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoredShapesTest {

    /** The fingerprint at the 3.7 merge, the last build that stored {@code LexiconDocument}. */
    static final String HELD_THE_LEXICON = "446b2d437d0c6c4b3542aacfe8ab493061e72ec9d1f9ad47b9484ce063d5f46a";

    /** The fingerprint at task 4.7 (commit 9d4f966), the last build that stored a summary of each finished chapter. */
    static final String HELD_THE_SUMMARY_STORE = "e2d2aedc1e7edec219ca64e7d737876dbf39a08dbf679809122f062caca26803";

    /** The fingerprint at commit f3aa654 (task 8.6), the last build whose brief stored an apostrophe, quotes, an address and conventions. */
    static final String HELD_THE_BRIEF_CHOICES = "fd75bc96b7929c105f6fd4da91f0a1650c6fef3e3e7c5a3cb773ebb6bfa21657";

    private enum Colour {
        RED,
        BLUE
    }

    private record Inner(Colour colour, int weight) {}

    private record Small(String name, List<Inner> parts, Map<String, Integer> counts) {}

    private record SmallRenamed(String name, List<Inner> parts, Map<String, Integer> counts) {}

    private record SmallGrown(String name, List<Inner> parts, Map<String, Integer> counts, boolean extra) {}

    private record InnerTyped(Colour colour, long weight) {}

    private record SmallRetyped(String name, List<InnerTyped> parts, Map<String, Integer> counts) {}

    @Test
    void describe_record_listsComponentsByNameWithNestedRecordsAndEnumsInline() {
        assertThat(StoredShapes.describe(List.of(Small.class)))
                .isEqualTo("{counts:java.util.Map<java.lang.String,java.lang.Integer>,name:java.lang.String,"
                        + "parts:java.util.List<{colour:enum[BLUE,RED],weight:int}>}");
    }

    @Test
    void fingerprint_tinyRecord_isThePinnedValue() {
        assertThat(StoredShapes.fingerprint(List.of(Small.class)))
                .isEqualTo("756bd83380ce887aff7e96fe169b61342aaa71e3ef0929cacfad16da8942754b");
    }

    @Test
    void fingerprint_sameShapeUnderAnotherName_isEqual() {
        assertThat(StoredShapes.fingerprint(List.of(SmallRenamed.class)))
                .isEqualTo(StoredShapes.fingerprint(List.of(Small.class)));
    }

    @Test
    void fingerprint_componentAdded_differs() {
        assertThat(StoredShapes.fingerprint(List.of(SmallGrown.class)))
                .isNotEqualTo(StoredShapes.fingerprint(List.of(Small.class)));
    }

    @Test
    void fingerprint_nestedComponentRetyped_differs() {
        assertThat(StoredShapes.fingerprint(List.of(SmallRetyped.class)))
                .isNotEqualTo(StoredShapes.fingerprint(List.of(Small.class)));
    }

    @Test
    void fingerprint_afterEngineFields_differsFromTheStoredOne() {
        final String described = StoredShapes.describe(StoredShapes.ROOTS);
        final String withoutNewFields = described.replace("engineChoice:", "").replace("probeVerdicts:", "");

        assertThat(described).contains("engineChoice:", "engineVersion:", "nativeOfferDeclined:", "probeVerdicts:");
        assertThat(withoutNewFields).isNotEqualTo(described);
    }

    @Test
    void fingerprint_afterModelOverrides_differsFromTheStoredOne() {
        final String described = StoredShapes.describe(StoredShapes.ROOTS);
        final String withoutNewFields = described
                .replace("samplingOverride:", "")
                .replace("thinkingOverride:", "")
                .replace(",scope:java.lang.String", "");

        assertThat(described)
                .contains("thinkingOverride:enum[ALLOW_PROOFREAD_AND_NAMES,ALWAYS,RECOMMENDED]")
                .contains("samplingOverride:{minP:java.lang.Double,mode:enum[CUSTOM,PROFILE_DEFAULT]")
                .contains("scope:java.lang.String");
        assertThat(withoutNewFields).isNotEqualTo(described);
    }

    // Proves the stored glossary shape carries the lemma fields, so a database from before them is reset.
    @Test
    void fingerprint_afterLemmaEntries_differsFromTheStoredOne() {
        final String described = StoredShapes.describe(StoredShapes.ROOTS);
        final String withoutNewFields = described
                .replace("forms:", "")
                .replace("lemmaInferred:", "")
                .replace("targetState:", "")
                .replace("placeKind:", "");

        assertThat(described)
                .contains("forms:java.util.List<java.lang.String>")
                .contains("lemmaInferred:boolean")
                .contains("targetState:enum[LOCKED,PINNED,SUGGESTED]")
                .contains("placeKind:enum[CITY,COUNTRY,REGION,RIVER]")
                .contains("genderOrigin:enum[BOOK,LIKELY,RULE,USER]");
        assertThat(withoutNewFields).isNotEqualTo(described);
    }

    // The proofread verdict lives on the segment record and a gender-changed deferral exists, so a database from before
    // task 13.2 is set aside; since task 13.8 the verdict also keeps the masked text and the findings before a kept
    // rewrite, for Undo proofread.
    @Test
    void describe_afterProofreadVerdict_holdsTheVerdictOnTheSegment() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains(
                        "proofread:{before:java.lang.String,findingsBefore:java.util.List<{kind:",
                        "fingerprint:java.lang.String,maskedBefore:java.lang.String,"
                                + "outcome:enum[KEPT,PROPOSED,REJECTED,UNCHANGED],reason:java.lang.String,",
                        "statusBefore:enum[",
                        "GENDER_CHANGED");
    }

    // The export record keeps the proofread summary instead of the count the consistency check verified, so a database
    // from before is set aside.
    @Test
    void describe_afterProofreadSummary_holdsItOnTheExport() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains("proofread:{awaitingGender:java.util.List<{character:java.lang.String,segments:int,"
                        + "suggested:boolean}>,reRead:int,suggestedGenderSegments:int,"
                        + "toReview:int,unknownGenderSegments:int,waiting:int}")
                .doesNotContain("verifiedSegments");
    }

    // The project carries which Prepare steps finished, so a database from before is set aside.
    @Test
    void describe_afterPrepareState_holdsBriefDoneAndNamesDone() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS)).contains("prepare:{briefDone:boolean,namesDone:boolean}");
    }

    @Test
    void fingerprint_withoutTheLexiconRoot_differsFromTheRecordedOldOne() {
        assertThat(StoredShapes.current()).isNotEqualTo(HELD_THE_LEXICON);
    }

    @Test
    void fingerprint_withoutTheChapterSummaryRoot_differsFromTheRecordedOldOne() {
        assertThat(StoredShapes.current()).isNotEqualTo(HELD_THE_SUMMARY_STORE);
    }

    @Test
    void current_twoCalls_answerTheSameFingerprint() {
        assertThat(StoredShapes.current()).isEqualTo(StoredShapes.current()).hasSize(64);
    }

    // The per-kind speeds stay among the stored shapes and the old measured one is gone.
    @Test
    void describe_afterSecondsPerCall_holdsThemAndNoMeasuredSecondsPerSegment() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains("secondsPerCall:")
                .doesNotContain("measuredSecondsPerSegment");
    }

    // The brief holds nothing the window cannot set, so a database that stored the four is set aside (design D26).
    @Test
    void describe_bookBrief_holdsNoApostropheQuoteAddressOrConventions() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .doesNotContain(
                        "apostrophe:java.lang.String",
                        "quoteStyle:{",
                        "defaultAddress:{",
                        "QUOTE_STYLE",
                        "DEFAULT_ADDRESS");
    }

    @Test
    void fingerprint_bookBriefWithoutTheFourComponents_differsFromTheRecordedOldOne() {
        assertThat(StoredShapes.current()).isNotEqualTo(HELD_THE_BRIEF_CHOICES);
    }

    // A segment record no longer counts repair rounds (its components are listed in name order, so the reviewed mark
    // now follows the rejected reply directly), and a database that stored the count is set aside.
    @Test
    void describe_afterRepairRoundsGone_holdsNoRepairRounds() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains("rejectedTarget:java.lang.String,reviewed:boolean")
                .doesNotContain("repairRounds:");
    }

    // The brief, the suggestion's fields, the call kinds and the context snapshot hold no chapter summary and no story
    // shape, so a database that stored them is set aside.
    @Test
    void describe_afterChapterSummariesGone_holdsNoSummaryAndNoStoryShape() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .doesNotContain(
                        "chapterKey:",
                        "storyShape:",
                        "chapterSummaries:",
                        "chapterSummaryKeys:",
                        "STORY_SHAPE",
                        "CHAPTER_SUMMARY");
    }

    // The segment path gains the last draft, so a database stored before it is set aside (ADR-0043).
    @Test
    void describe_afterLastDraft_listsItAmongTheSegmentPaths() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS)).contains("LAST_DRAFT");
    }

    // A glossary entry no longer marks that a first-name list was tried for its gender, so a database that stored the
    // mark is set aside (design D9).
    @Test
    void describe_afterGenderRulesGone_holdsNoGenderSeedTried() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains("noGenderEvidence:boolean")
                .doesNotContain("genderSeedTried");
    }

    // A glossary entry no longer keeps the answer to the meaning-name question Start used to ask, so a database that
    // stored it is set aside (design D9).
    @Test
    void describe_afterMeaningChoiceGone_holdsNoMeaningChoice() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS))
                .contains("meaning:java.lang.String")
                .doesNotContain("meaningChoice:", "TRANSCRIBE_GLOSS");
    }

    // A brief marks a quality the AI model chooses at the first start, so a database from before is set aside (D9).
    @Test
    void describe_afterDialByModel_listsItOnTheBrief() {
        assertThat(StoredShapes.describe(StoredShapes.ROOTS)).contains("dialByModel:boolean");
    }
}

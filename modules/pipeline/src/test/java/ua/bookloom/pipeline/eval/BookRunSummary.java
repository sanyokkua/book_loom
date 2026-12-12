package ua.bookloom.pipeline.eval;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * What one whole-book run decided and measured, written as {@code book-run.json}. Every count is computed by code from
 * the stored project or the exported files, never by a model.
 *
 * @param book the source book's file name
 * @param model the model every stage called
 * @param dial the quality dial of the brief
 * @param brief the brief the run translated under
 * @param end how the translation job ended
 * @param calls the model calls, by call kind
 * @param preparation who prepared the book: {@link #PREPARATION_RUN}, the run's own Prepare stage
 * @param minutes the wall-clock minutes from import to the export
 * @param segments the segments of the book
 * @param flaggedSegments the segments the run left flagged
 * @param characters the glossary's characters by how their gender is known
 * @param written the book as exported, or null when the export failed
 * @param byKind the calls, seconds and tokens of every model call of the run, by call kind
 * @param sourceLanguageSegments the exported segments whose written text is the source's own (a proxy; see
 *     {@link BookRunCounts})
 * @param sourceLanguageIds the ids of those segments; an id is not book text
 * @param proofreadReasons the segments still marked after the run, by the reason's text up to its first colon
 * @param proofread what the Proofread stage read, listed, kept and refused
 * @param drafts how many last drafts were made and how many flagged segments stayed without a translation
 * @param errors the stages that ended in an error, as {@code stage: code}
 */
record BookRunSummary(
        String book,
        String model,
        String dial,
        BriefChoice brief,
        String end,
        Calls calls,
        String preparation,
        double minutes,
        int segments,
        int flaggedSegments,
        Characters characters,
        @Nullable Written written,
        Map<String, KindTotals> byKind,
        int sourceLanguageSegments,
        List<String> sourceLanguageIds,
        Map<String, Integer> proofreadReasons,
        Proofread proofread,
        Drafts drafts,
        List<String> errors) {

    /** The file name of the report in the output directory. */
    static final String FILE = "book-run.json";

    /** The value of {@code preparation} when the run's own Prepare stage made the brief and the names. */
    static final String PREPARATION_RUN = "run";

    /** Copies the lists and maps; the maps keep their order, so the file reads the same on every run. */
    BookRunSummary {
        Objects.requireNonNull(book, "book");
        byKind = Collections.unmodifiableMap(new TreeMap<>(byKind));
        sourceLanguageIds = List.copyOf(sourceLanguageIds);
        proofreadReasons = Collections.unmodifiableMap(new TreeMap<>(proofreadReasons));
        errors = List.copyOf(errors);
    }

    /**
     * What the Proofread stage did, from its job events and its calls; ids and counts only, never book text.
     *
     * @param windowsPlanned the windows the rounds meant to read
     * @param windowsRead the windows whose reply was read
     * @param windowsLost the planned windows that gave no reading (an unreadable or cut reply)
     * @param cutReplies the Proofread calls that ended at the length limit
     * @param listedReasons the segments the stage listed, by reason prefix; "unmarked" when it listed no reason
     * @param outcomes the read segments by outcome
     * @param refusedBy the refused rewrites by the veto that refused them
     * @param keptIds the segments whose rewrite was kept
     * @param equalScoreKeptIds the kept segments whose text holds an edit kept only at an equal score
     * @param refusedIds the segments whose rewrite was refused
     */
    record Proofread(
            int windowsPlanned,
            int windowsRead,
            int windowsLost,
            int cutReplies,
            Map<String, Integer> listedReasons,
            Map<String, Integer> outcomes,
            Map<String, Integer> refusedBy,
            List<String> keptIds,
            List<String> equalScoreKeptIds,
            List<String> refusedIds) {

        /** Copies the maps and lists in a fixed order, so the file reads the same on every run. */
        public Proofread {
            listedReasons = Collections.unmodifiableMap(new TreeMap<>(listedReasons));
            outcomes = Collections.unmodifiableMap(new TreeMap<>(outcomes));
            refusedBy = Collections.unmodifiableMap(new TreeMap<>(refusedBy));
            keptIds = keptIds.stream().distinct().sorted().toList();
            equalScoreKeptIds = equalScoreKeptIds.stream().distinct().sorted().toList();
            refusedIds = refusedIds.stream().distinct().sorted().toList();
        }
    }

    /**
     * The last draft's figures.
     *
     * @param lastDraftsMade the segments decided on the last-draft path
     * @param noTranslation the flagged segments with no translation of any kind
     * @param noTranslationWithoutLastDraft those that never had a last draft made and no person touched
     */
    record Drafts(int lastDraftsMade, int noTranslation, int noTranslationWithoutLastDraft) {}

    /**
     * What the model calls of one kind came to.
     *
     * @param calls the calls made
     * @param seconds the wall-clock seconds of all of them
     * @param promptTokens the prompt tokens the provider reported, or null when it reported none
     * @param outputTokens the completion tokens the provider reported, or null when it reported none
     */
    record KindTotals(
            int calls,
            double seconds,
            @Nullable Long promptTokens,
            @Nullable Long outputTokens) {}

    /**
     * The brief the run translated under.
     *
     * @param suggested whether a brief suggestion call was answered (a proxy for the suggestion being used); false when none was and the defaults stand
     * @param source the source language tag
     * @param target the target language tag
     * @param genre the genre, or null
     * @param register the register
     * @param voiceEra the voice and era, or null
     * @param audience the audience, or null
     * @param names the name policy
     * @param narrator the narrator's person
     * @param narratorGender the narrator's gender
     * @param narratorGenderOrigin who decided the narrator's gender
     */
    record BriefChoice(
            boolean suggested,
            String source,
            String target,
            String genre,
            String register,
            String voiceEra,
            String audience,
            String names,
            String narrator,
            String narratorGender,
            String narratorGenderOrigin) {}

    /**
     * Model calls by call kind.
     *
     * @param briefSuggestion the calls of the brief kinds
     * @param names the calls of the names kinds
     * @param translation every other call
     */
    record Calls(int briefSuggestion, int names, int translation) {

        /** The calls of all stages. */
        int total() {
            return briefSuggestion + names + translation;
        }
    }

    /**
     * The glossary's characters by how their gender is known.
     *
     * @param verified a gender the person set or the run verified
     * @param suggested a gender that is only a guess
     * @param none no gender
     */
    record Characters(int verified, int suggested, int none) {}

    /**
     * One exported file read back against its source.
     *
     * @param file the exported book's file name
     * @param aligned the segments of the export paired with the source's
     * @param unaligned the source segments the export does not hold
     * @param latinWords the words left in Latin letters in a target of another script, identifiers excepted
     * @param alphabetWords the words holding a letter the target language's alphabet does not have
     * @param flaggedWritten the flagged segments the export wrote with their machine target
     * @param awaitingGenderSegments the segments that wait on a character's unknown gender
     * @param detectors the segments each deterministic detector fires on, by detector name
     */
    record Written(
            String file,
            int aligned,
            int unaligned,
            int latinWords,
            int alphabetWords,
            int flaggedWritten,
            int awaitingGenderSegments,
            Map<String, Integer> detectors) {

        /** Copies the detector counts. */
        Written {
            detectors = Map.copyOf(detectors);
        }
    }
}

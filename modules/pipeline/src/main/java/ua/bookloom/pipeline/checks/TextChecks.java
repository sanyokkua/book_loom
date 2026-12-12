package ua.bookloom.pipeline.checks;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.UnitRole;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.util.lang.Languages;

/**
 * The deterministic text checks that need no model, run on one segment's display texts — a defect found here is a
 * fact, not an opinion, so a blocking finding fails the segment before any repair is asked. Blocking: a word that
 * mixes alphabets, a quote pair the source balanced and the target did not, a paragraph left in the source language.
 * A glossary name swapped for another one and a run of source Latin words left in a target of another script block too. Soft: a doubled word, a spacing artefact, a changed number, a glossary name lost or spelled another way, untranslated function words. The length check stays beside the other soft checks in
 * {@code qa}, where its band and its blend weight live.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TextChecks {

    /**
     * Runs every deterministic text check on one segment.
     *
     * @param source the source's display text
     * @param target the candidate's display text, with kept names and protected tokens already out
     * @param sourceLanguage the source language tag, or {@code null} when none is declared
     * @param targetLanguage the target language tag
     * @param glossaryPairs {@code term → target} lines of the glossary names the segment holds, which the vocative check
     *     holds the target to; never null, empty when there are none
     * @param keptTerms the terms Keep original keeps as written, which the Latin-run check leaves alone;
     *     never null, empty when there are none
     * @return the findings, blocking ones first within each check's order; empty when the text is clean or has nothing
     *     but digits and locators (an ISBN or a web address is nobody's language); never null
     */
    public static List<CheckFinding> run(
            final String source,
            final String target,
            @Nullable final String sourceLanguage,
            final String targetLanguage,
            final List<String> glossaryPairs,
            final List<String> keptTerms) {
        return run(source, target, sourceLanguage, targetLanguage, glossaryPairs, keptTerms, UnitRole.BODY);
    }

    /**
     * Runs every deterministic text check on one segment of a unit with the given role. The Latin-run check is for
     * running prose: a copyright page, a title or front matter legitimately holds Latin words (a publisher's line), so
     * it is skipped outside {@link UnitRole#BODY}.
     *
     * @param source the source's display text
     * @param target the candidate's display text, with kept names and protected tokens already out
     * @param sourceLanguage the source language tag, or {@code null} when none is declared
     * @param targetLanguage the target language tag
     * @param glossaryPairs {@code term → target} lines of the glossary names the segment holds; never null
     * @param keptTerms the terms Keep original keeps as written; never null
     * @param role the role of the unit the segment belongs to; never null
     * @return the findings, as {@link #run(String, String, String, String, List, List)}
     */
    public static List<CheckFinding> run(
            final String source,
            final String target,
            @Nullable final String sourceLanguage,
            final String targetLanguage,
            final List<String> glossaryPairs,
            final List<String> keptTerms,
            final UnitRole role) {
        return run(new TextCheckInput(
                source, target, sourceLanguage, targetLanguage, glossaryPairs, keptTerms, role, List.of()));
    }

    /**
     * Runs every deterministic text check on one segment, knowing which glossary renderings are pinned.
     *
     * @return the findings, as {@link #run(String, String, String, String, List, List)}
     */
    public static List<CheckFinding> run(final TextCheckInput input) {
        final List<CheckFinding> findings = reread(input);
        report(findings);
        return findings;
    }

    /**
     * Runs the checks again on a text a decision was already logged for, such as a refused reply the export reads:
     * the findings come back at DEBUG only, because the WARN of each blocking one was written when it was decided,
     * and the export re-reads every flagged segment each time its statement is shown.
     *
     * @param input the non-null text to check
     * @return the findings, as {@link #run(TextCheckInput)}
     */
    public static List<CheckFinding> reread(final TextCheckInput input) {
        Objects.requireNonNull(input, "input");
        if (NonProse.isLocatorOnly(input.target())) {
            log.debug("Text checks skipped: the target is only digits and locators");
            return List.of();
        }
        return runOn(input);
    }

    // The identifiers are overwritten by filler first: no language or script check may hold them against the text.
    private static List<CheckFinding> runOn(final TextCheckInput input) {
        final @Nullable String sourceLanguage = input.sourceLanguage();
        final String targetLanguage = input.targetLanguage();
        final String source = Identifiers.masked(input.source());
        final String target = Identifiers.masked(input.target());
        final List<CheckFinding> findings = new ArrayList<>(IdentifierCheck.find(input.source(), input.target()));
        ResidueCheck.find(source, target, targetLanguage)
                .or(() -> ResidueCheck.addedLabel(source, target, input.role()))
                .ifPresent(findings::add);
        findings.addAll(ScriptPurityCheck.find(source, target, Languages.scriptOf(targetLanguage)));
        QuoteBalanceCheck.find(source, target, sourceLanguage, targetLanguage).ifPresent(findings::add);
        findings.addAll(LanguageIdentityCheck.find(target, sourceLanguage, targetLanguage));
        latinRun(input, source, target, findings);
        withoutResidueInLatinRuns(findings, target, sourceLanguage, targetLanguage);
        findings.addAll(AddressMixCheck.find(target, targetLanguage));
        findings.addAll(AddressMixCheck.parity(source, target, sourceLanguage, targetLanguage));
        findings.addAll(DuplicateWordCheck.find(source, target));
        findings.addAll(SpacingCheck.find(source, target));
        SentenceCountCheck.find(source, target, sourceLanguage, targetLanguage).ifPresent(findings::add);
        findings.addAll(glossaryNameChecks(
                source, target, sourceLanguage, targetLanguage, input.glossaryPairs(), input.pinnedTargets()));
        findings.addAll(NumberCheck.find(source, target));
        TerminalMarkCheck.find(source, target, input.role()).ifPresent(findings::add);
        log.debug("Text checks found {} finding(s)", findings.size());
        return List.copyOf(findings);
    }

    private static void latinRun(
            final TextCheckInput input, final String source, final String target, final List<CheckFinding> findings) {
        if (input.role() != UnitRole.BODY) {
            log.debug("Latin run check skipped: the unit is {}", input.role());
        } else if (findings.stream().noneMatch(finding -> finding.kind() == FindingKind.LEFTOVER_LANGUAGE)) {
            findings.addAll(
                    LatinRunCheck.find(source, target, Languages.scriptOf(input.targetLanguage()), input.keptTerms()));
        }
    }

    // A Latin run already names the English words it holds; counting them again as residue would make one copied
    // phrase two findings, so the residue finding is read again with the runs left out.
    private static void withoutResidueInLatinRuns(
            final List<CheckFinding> findings,
            final String target,
            @Nullable final String sourceLanguage,
            final String targetLanguage) {
        final List<TextSpan> runs = findings.stream()
                .filter(finding -> finding.kind() == FindingKind.LATIN_RUN)
                .map(CheckFinding::span)
                .toList();
        final boolean residue =
                findings.stream().anyMatch(finding -> finding.kind() == FindingKind.FUNCTION_WORD_RESIDUE);
        log.debug("Residue against Latin runs: runs={} residue={}", runs.size(), residue);
        if (runs.isEmpty() || !residue) {
            return;
        }
        final int at = findings.indexOf(findings.stream()
                .filter(finding -> finding.kind() == FindingKind.FUNCTION_WORD_RESIDUE)
                .findFirst()
                .orElseThrow());
        findings.remove(at);
        LanguageIdentityCheck.residueOutside(target, sourceLanguage, targetLanguage, runs)
                .ifPresent(left -> findings.add(at, left));
    }

    // The vocative and the swap check hold the target to the glossary's renderings with the same stem rule.
    private static List<CheckFinding> glossaryNameChecks(
            final String source,
            final String target,
            @Nullable final String sourceLanguage,
            final String targetLanguage,
            final List<String> glossaryPairs,
            final List<String> pinnedTargets) {
        final List<String> alternations = LanguageRules.bundled().stemAlternations(targetLanguage);
        final List<CheckFinding> found =
                new ArrayList<>(VocativeCheck.find(source, target, glossaryPairs, alternations, sourceLanguage));
        found.addAll(NameSwapCheck.find(source, target, glossaryPairs, alternations, sourceLanguage));
        found.addAll(NameLossCheck.find(source, target, glossaryPairs, sourceLanguage, targetLanguage, pinnedTargets));
        return found;
    }

    /**
     * How many words a display text writes twice in a row.
     *
     * @param display the display text; never null
     * @return the number of doubled words, zero when there is none
     */
    public static int doubledWords(final String display) {
        return DuplicateWordCheck.find("", display).size();
    }

    private static void report(final List<CheckFinding> findings) {
        for (final CheckFinding finding : findings) {
            if (finding.blocking()) {
                log.warn(
                        "Text check {} blocks acceptance at {}..{}",
                        finding.kind(),
                        finding.span().start(),
                        finding.span().end());
            }
            log.trace("Text check {} span: {}", finding.kind(), finding.span().text());
        }
    }
}

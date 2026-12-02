package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.project.Gender;

/** The bundled first-name lists tell a listed first name's gender and say nothing about a name both genders use. */
class GivenNamesTest {

    @ParameterizedTest
    @CsvSource({
        "John,en,MALE",
        "Rosalind,en,FEMALE",
        "Rosalind Marsh,en,FEMALE",
        "Edwin,en,MALE",
        "Іван,uk,MALE",
        "Оксана,uk,FEMALE",
        "Сергей,ru,MALE",
        "Анна,ru,FEMALE",
        "Mary,en-GB,FEMALE",
        "Johnny Brandle,en,MALE",
        "Jeff,en,MALE",
        "Becky,en,FEMALE"
    })
    void genderOf_listedFirstName_isTheListedGender(final String term, final String language, final Gender expected) {
        assertThat(GivenNames.genderOf(term, language)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Alex", "Sam", "Chris", "Jamie", "Taylor", "Mark", "Will", "Rose", "Thornwick", "john"})
    void genderOf_unisexCommonWordOrUnlistedOrLowerCase_isEmpty(final String term) {
        assertThat(GivenNames.genderOf(term, "en")).isEmpty();
    }

    @Test
    void genderOf_languageWithoutAList_isEmpty() {
        assertThat(GivenNames.genderOf("John", "de")).isEmpty();
        assertThat(GivenNames.genderOf("John", null)).isEmpty();
    }

    @Test
    void genderOf_termOfMoreThanThreeWords_isEmpty() {
        assertThat(GivenNames.genderOf("John the Elder of Wales", "en")).isEmpty();
    }
}

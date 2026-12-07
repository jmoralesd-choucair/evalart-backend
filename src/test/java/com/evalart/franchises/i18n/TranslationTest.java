package com.evalart.franchises.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.domain.model.Franchise;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TranslationTest {

    private static Franchise franchise(String es, String en) {
        return new Franchise("1", es, en, Instant.EPOCH, Instant.EPOCH, null);
    }

    @Test
    void englishRequestUsesEnglishNameWhenPresent() {
        assertThat(franchise("Hamburguesas", "Burgers").nameIn(Language.EN)).isEqualTo("Burgers");
    }

    @Test
    void englishRequestFallsBackToSpanishWhenMissingOrBlank() {
        assertThat(franchise("Hamburguesas", null).nameIn(Language.EN)).isEqualTo("Hamburguesas");
        assertThat(franchise("Hamburguesas", " ").nameIn(Language.EN)).isEqualTo("Hamburguesas");
    }

    @Test
    void spanishRequestAlwaysUsesSpanishName() {
        assertThat(franchise("Hamburguesas", "Burgers").nameIn(Language.ES)).isEqualTo("Hamburguesas");
    }

    @Test
    void unknownLanguageCodeFallsBackToSpanish() {
        assertThat(Language.fromCode("fr")).isEqualTo(Language.ES);
        assertThat(Language.fromCode("EN")).isEqualTo(Language.EN);
    }

    @Test
    void translatedNameTrimsAndTurnsBlankEnglishIntoNull() {
        TranslatedName name = TranslatedName.of("  Hola  ", "   ");
        assertThat(name.esName()).isEqualTo("Hola");
        assertThat(name.enName()).isNull();
    }
}

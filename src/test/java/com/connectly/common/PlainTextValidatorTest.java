package com.connectly.common;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlainTextValidatorTest {

    record SingleLine(@PlainText String text) {
    }

    record MultiLine(@PlainText(multiline = true) String text) {
    }

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void ordinaryTextInAnyLanguageIsAccepted() {
        for (String text : new String[]{"hello", "Café déjà vu", "日本語のテキスト", "مرحبا بالعالم", "שלום", "😀 emoji 👨‍👩‍👧", "a‍b", "O'Brien <b>bold</b> & co"}) {
            assertThat(validator.validate(new SingleLine(text))).as(text).isEmpty();
        }
        assertThat(validator.validate(new SingleLine(null))).isEmpty();
        assertThat(validator.validate(new SingleLine(""))).isEmpty();
    }

    @Test
    void controlCharactersAreRefused() {
        for (String text : new String[]{"a\u0000b", "bell\u0007", "esc\u001b[31m", "del\u007f", "c1\u0085", "tab\there", "line\nbreak", "cr\rreturn"}) {
            assertThat(validator.validate(new SingleLine(text))).as(text.replace("\u0000", "NUL")).hasSize(1);
        }
    }

    @Test
    void lineBreaksAndTabsAreAllowedOnlyInMultilineFields() {
        assertThat(validator.validate(new MultiLine("first\nsecond\r\n\tindented"))).isEmpty();
        assertThat(validator.validate(new MultiLine("a\u0000b"))).hasSize(1);
        assertThat(validator.validate(new MultiLine("bell\u0007"))).hasSize(1);
    }

    @Test
    void textDirectionOverridesAndSeparatorsAreRefused() {
        assertThat(validator.validate(new SingleLine("evil‮txt.exe"))).hasSize(1);
        assertThat(validator.validate(new SingleLine("‪embedded"))).hasSize(1);
        assertThat(validator.validate(new SingleLine("sep arator"))).hasSize(1);
        assertThat(validator.validate(new MultiLine("para graph"))).hasSize(1);
        // The invisible left-to-right / right-to-left marks that real bidirectional text uses are fine.
        assertThat(validator.validate(new SingleLine("abc‏def‎"))).isEmpty();
    }

    @Test
    void halfASurrogatePairIsRefused() {
        assertThat(validator.validate(new SingleLine("broken\uD83D"))).hasSize(1);
        assertThat(validator.validate(new SingleLine("whole 😀"))).isEmpty();
    }
}

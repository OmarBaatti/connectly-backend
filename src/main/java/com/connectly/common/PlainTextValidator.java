package com.connectly.common;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PlainTextValidator implements ConstraintValidator<PlainText, CharSequence> {

    private boolean multiline;

    @Override
    public void initialize(PlainText annotation) {
        this.multiline = annotation.multiline();
    }

    @Override
    public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
        return value == null || isPlain(value, multiline);
    }

    /** Also used directly where a value is checked by hand (GraphQL arguments). */
    public static boolean isPlain(CharSequence text, boolean multiline) {
        for (int i = 0; i < text.length(); ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            if (cp == '\n' || cp == '\r' || cp == '\t') {
                if (!multiline) {
                    return false;
                }
                continue;
            }
            boolean forbidden = Character.isISOControl(cp)
                    || (cp >= 0x202A && cp <= 0x202E)          // bidirectional embedding and override
                    || cp == 0x2028 || cp == 0x2029            // line and paragraph separators
                    || Character.getType(cp) == Character.SURROGATE;   // half of a surrogate pair
            if (forbidden) {
                return false;
            }
        }
        return true;
    }
}

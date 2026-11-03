package com.connectly.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The text must be plain: no control characters (NUL, escape, ...), no invisible text-direction
 * overrides that could make a message look like something else, no line/paragraph separators. Line
 * breaks and tabs are allowed only with {@code multiline = true}. Rejecting such input is safer
 * than silently altering it, and it keeps characters PostgreSQL cannot store (NUL) from
 * turning into server errors. HTML is not stripped: text is stored as typed and must be escaped
 * where it is displayed, which React does by default.
 */
@Documented
@Constraint(validatedBy = PlainTextValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface PlainText {

    String message() default "contains characters that are not allowed";

    boolean multiline() default false;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}

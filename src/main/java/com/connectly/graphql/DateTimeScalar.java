package com.connectly.graphql;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * The custom scalar {@code DateTime}: an {@link Instant} sent as an ISO-8601 UTC string. A
 * scalar teaches GraphQL how to turn a Java type into JSON and back.
 */
public final class DateTimeScalar {

    public static final GraphQLScalarType INSTANCE = GraphQLScalarType.newScalar()
            .name("DateTime")
            .description("ISO-8601 UTC timestamp, e.g. 2026-11-02T20:00:00Z")
            .coercing(new Coercing<Instant, String>() {

                @Override
                public String serialize(Object result, GraphQLContext context, Locale locale) {
                    if (result instanceof Instant instant) {
                        return instant.toString();
                    }
                    if (result instanceof OffsetDateTime offset) {
                        return offset.toInstant().toString();
                    }
                    throw new CoercingSerializeException("Cannot serialize " + result.getClass().getSimpleName() + " as DateTime");
                }

                @Override
                public Instant parseValue(Object input, GraphQLContext context, Locale locale) {
                    if (input instanceof String text) {
                        return parse(text, true);
                    }
                    throw new CoercingParseValueException("DateTime must be a string");
                }

                @Override
                public Instant parseLiteral(Value<?> input, CoercedVariables variables, GraphQLContext context, Locale locale) {
                    if (input instanceof StringValue text) {
                        return parse(text.getValue(), false);
                    }
                    throw new CoercingParseLiteralException("DateTime must be a string");
                }

                @Override
                public Value<?> valueToLiteral(Object input, GraphQLContext context, Locale locale) {
                    return StringValue.of(serialize(input, context, locale));
                }

                private Instant parse(String text, boolean value) {
                    try {
                        return Instant.parse(text);
                    } catch (DateTimeParseException e) {
                        String message = "Not an ISO-8601 UTC timestamp: " + text;
                        throw value ? new CoercingParseValueException(message) : new CoercingParseLiteralException(message);
                    }
                }
            })
            .build();

    private DateTimeScalar() {
    }
}

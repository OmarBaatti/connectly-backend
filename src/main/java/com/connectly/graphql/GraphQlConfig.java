package com.connectly.graphql;

import com.connectly.chat.RoomResponse;
import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import graphql.schema.GraphQLObjectType;
import graphql.TypeResolutionEnvironment;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/** Wiring that annotations cannot express: the scalar, the interface and union type resolvers, and query limits. */
@Configuration
public class GraphQlConfig {

    /** A query nested deeper than this is refused before it runs. */
    static final int MAX_QUERY_DEPTH = 10;

    /** Total fields a query may select; a normal screen needs well under a hundred. */
    static final int MAX_QUERY_COMPLEXITY = 300;

    @Bean
    RuntimeWiringConfigurer connectlyWiring() {
        return wiring -> wiring
                .scalar(DateTimeScalar.INSTANCE)
                // A GraphQL interface or union needs to be told which concrete type an object is.
                .type("Room", type -> type.typeResolver(GraphQlConfig::resolveRoom))
                .type("SearchResult", type -> type.typeResolver(env -> {
                    if (env.getObject() instanceof UserHit) {
                        return env.getSchema().getObjectType("UserHit");
                    }
                    return resolveRoom(env);
                }));
    }

    /** Counts every selected field, so a query that repeats one field under thousands of aliases is refused too. */
    @Bean
    MaxQueryComplexityInstrumentation maxQueryComplexity() {
        return new MaxQueryComplexityInstrumentation(MAX_QUERY_COMPLEXITY);
    }

    @Bean
    MaxQueryDepthInstrumentation maxQueryDepth() {
        return new MaxQueryDepthInstrumentation(MAX_QUERY_DEPTH);
    }

    private static GraphQLObjectType resolveRoom(TypeResolutionEnvironment env) {
        RoomResponse room = env.getObject();
        String name = switch (room.type()) {
            case GLOBAL -> "GlobalRoom";
            case COUNTRY -> "CountryRoom";
            case REGION -> "RegionRoom";
            case INTEREST -> "InterestRoom";
        };
        return env.getSchema().getObjectType(name);
    }
}

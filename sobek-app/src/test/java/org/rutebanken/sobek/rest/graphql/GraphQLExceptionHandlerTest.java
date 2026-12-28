package org.rutebanken.sobek.rest.graphql;

import graphql.GraphQLError;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.language.SourceLocation;
import graphql.schema.DataFetchingEnvironment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.execution.ErrorType;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GraphQLExceptionHandlerTest {

    private final GraphQLExceptionHandler handler = new GraphQLExceptionHandler();
    private final DataFetchingEnvironment env = mock(DataFetchingEnvironment.class, Answers.RETURNS_DEEP_STUBS);

    @BeforeEach
    void field() {
        when(env.getExecutionStepInfo().getPath()).thenReturn(ResultPath.parse("/createOrUpdateImage"));
        when(env.getField()).thenReturn(Field.newField("createOrUpdateImage").sourceLocation(new SourceLocation(1, 2)).build());
    }

    @Test
    @DisplayName("Losing to a concurrent change is a client error that asks to try again, and does not show the SQL")
    void dataIntegrityViolationIsNeutralClientError() {
        GraphQLError error = handler.resolveToSingleError(new DataIntegrityViolationException(
                "could not execute statement [insert into image ...]",
                new SQLException("duplicate key value violates unique constraint \"uq_image_current\"")), env);

        assertThat(error).isNotNull();
        assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(error.getMessage()).isEqualTo("The data was changed by someone else at the same time, try again");
        assertThat(error.getPath()).containsExactly("createOrUpdateImage");
    }

    @Test
    @DisplayName("An unknown exception is left to the default handling")
    void otherExceptionsAreNotMapped() {
        assertThat(handler.resolveToSingleError(new IllegalStateException("x"), env)).isNull();
    }
}

package com.ema.shared.steps;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * One operation in a transform step. The JSON {@code op} field picks the record, so an unknown {@code op}
 * fails to parse.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "op")
@JsonSubTypes({
    @JsonSubTypes.Type(value = TransformOperation.Trim.class, name = "trim"),
    @JsonSubTypes.Type(value = TransformOperation.RenameColumn.class, name = "renameColumn"),
    @JsonSubTypes.Type(value = TransformOperation.FilterRows.class, name = "filterRows"),
    @JsonSubTypes.Type(value = TransformOperation.SelectColumns.class, name = "selectColumns")
})
public sealed interface TransformOperation {
    record Trim() implements TransformOperation {
    }

    record RenameColumn(
        @NotBlank(message = "The column to rename is required")
        String from,
        @NotBlank(message = "The new column name is required")
        String to
    ) implements TransformOperation {
    }

    // An empty "equals" is allowed, so rows with an empty value can be kept.
    record FilterRows(
        @NotBlank(message = "The column to filter on is required")
        String column,
        @NotNull(message = "The value to filter by is required")
        String equals
    ) implements TransformOperation {
    }

    record SelectColumns(
        @NotEmpty(message = "At least one column must be selected")
        List<@NotBlank(message = "Selected column names must not be blank") String> columns
    ) implements TransformOperation {
    }
}

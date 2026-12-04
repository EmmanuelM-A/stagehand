package com.ema.workerservice.unit.steps.csv;

import com.ema.shared.steps.TransformConfig;
import com.ema.shared.steps.TransformOperation;
import com.ema.shared.steps.TransformOperation.FilterRows;
import com.ema.shared.steps.TransformOperation.RenameColumn;
import com.ema.shared.steps.TransformOperation.SelectColumns;
import com.ema.shared.steps.TransformOperation.Trim;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.steps.csv.CsvTransformer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class CsvTransformerTest {
    private static final String INPUT = """
        date,amt,status,note
        2026-01-01,12.50,PAID, coffee\s
        2026-01-02,40,PENDING,books
        2026-01-03,7,PAID,"lunch, with team"
        """;

    private final CsvTransformer transformer = new CsvTransformer();

    private static Stream<Arguments> invalidTransforms() {
        return Stream.of(
            arguments("rename-missing-column", INPUT, List.of(new RenameColumn("missing", "x"))),
            arguments("rename-onto-existing-column", INPUT, List.of(new RenameColumn("amt", "date"))),
            arguments("filter-missing-column", INPUT, List.of(new FilterRows("missing", "x"))),
            arguments("select-missing-column", INPUT, List.of(new SelectColumns(List.of("date", "missing")))),
            arguments("column-renamed-earlier", INPUT, List.of(new RenameColumn("amt", "amount"), new FilterRows("amt", "1"))),
            arguments("column-dropped-earlier", INPUT, List.of(new SelectColumns(List.of("date")), new FilterRows("status", "PAID"))),
            arguments("empty-file", "", List.of(new Trim())),
            arguments("row-with-wrong-field-count", "a,b\n1,2\n3\n", List.of(new Trim())),
            arguments("unclosed-quote", "a,b\n1,\"oops\n", List.of(new Trim()))
        );
    }

    @Test
    void trim_should_strip_whitespace_from_every_value() {
        String output = transform("a,b\n x ,y\t\n", new Trim());

        assertThat(output).isEqualTo(csv("a,b", "x,y"));
    }

    @Test
    void rename_column_should_change_only_the_header() {
        String output = transform("amt,note\n1,x\n", new RenameColumn("amt", "amount"));

        assertThat(output).isEqualTo(csv("amount,note", "1,x"));
    }

    @Test
    void rename_column_to_its_own_name_should_change_nothing() {
        String output = transform("amt,note\n1,x\n", new RenameColumn("amt", "amt"));

        assertThat(output).isEqualTo(csv("amt,note", "1,x"));
    }

    @Test
    void filter_rows_should_keep_only_exact_matches() {
        String output = transform("status,id\nPAID,1\npaid,2\nPAID ,3\nPAID,4\n", new FilterRows("status", "PAID"));

        assertThat(output).isEqualTo(csv("status,id", "PAID,1", "PAID,4"));
    }

    @Test
    void filter_rows_with_an_empty_value_should_keep_rows_where_the_column_is_empty() {
        String output = transform("status,id\n,1\nPAID,2\n", new FilterRows("status", ""));

        assertThat(output).isEqualTo(csv("status,id", "\"\",1"));
    }

    @Test
    void select_columns_should_keep_only_those_columns_in_the_given_order() {
        String output = transform("a,b,c\n1,2,3\n", new SelectColumns(List.of("c", "a")));

        assertThat(output).isEqualTo(csv("c,a", "3,1"));
    }

    @Test
    void operations_should_apply_in_order_and_quote_values_that_need_it() {
        String output = transform(
            INPUT,
            new Trim(),
            new RenameColumn("amt", "amount"),
            new FilterRows("status", "PAID"),
            new SelectColumns(List.of("date", "amount", "note"))
        );

        assertThat(output).isEqualTo(csv(
            "date,amount,note",
            "2026-01-01,12.50,coffee",
            "2026-01-03,7,\"lunch, with team\""
        ));
    }

    @Test
    void a_header_only_file_should_produce_a_header_only_file() {
        String output = transform("a,b\n", new SelectColumns(List.of("b")));

        assertThat(output).isEqualTo(csv("b"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTransforms")
    void should_fail_the_step_for_an_invalid_transform(String label, String input, List<TransformOperation> operations) {
        StringWriter writer = new StringWriter();

        assertThatThrownBy(() -> transformer.transform(new StringReader(input), writer, new TransformConfig(operations)))
            .isInstanceOf(StepFailedException.class);
    }

    @Test
    void a_missing_column_should_fail_before_any_row_is_written() {
        StringWriter writer = new StringWriter();
        TransformConfig config = new TransformConfig(List.of(new Trim(), new FilterRows("missing", "x")));

        assertThatThrownBy(() -> transformer.transform(new StringReader(INPUT), writer, config))
            .isInstanceOf(StepFailedException.class);
        assertThat(writer.toString()).isEmpty();
    }

    private String transform(String input, TransformOperation... operations) {
        StringWriter writer = new StringWriter();
        transformer.transform(new StringReader(input), writer, new TransformConfig(List.of(operations)));
        return writer.toString();
    }

    private static String csv(String... lines) {
        return String.join("\r\n", lines) + "\r\n";
    }
}

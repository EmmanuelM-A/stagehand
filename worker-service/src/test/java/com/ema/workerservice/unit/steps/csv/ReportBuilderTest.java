package com.ema.workerservice.unit.steps.csv;

import com.ema.shared.steps.ReportConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.steps.csv.ReportBuilder;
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

class ReportBuilderTest {
    private static final String INPUT = """
        category,amount,tax
        travel,1000.00,10
        food,300.25,1.5
        travel,200.00,2
        food,40.25,0.5
        """;

    private final ReportBuilder reportBuilder = new ReportBuilder();

    private static Stream<Arguments> invalidReports() {
        return Stream.of(
            arguments("missing-group-by-column", INPUT, new ReportConfig("region", null)),
            arguments("missing-sum-column", INPUT, new ReportConfig(null, List.of("total"))),
            arguments("non-numeric-sum-value", "category,amount\nfood,abc\n", new ReportConfig(null, List.of("amount"))),
            arguments("empty-sum-value", "category,amount\nfood,\n", new ReportConfig(null, List.of("amount"))),
            arguments("row-with-wrong-field-count", "category,amount\nfood\n", new ReportConfig(null, null)),
            arguments("empty-file", "", new ReportConfig(null, null)),
            arguments("unclosed-quote", "category,amount\n\"food,1\n", new ReportConfig(null, null))
        );
    }

    @Test
    void grouped_report_should_have_one_row_per_value_sorted_by_value() {
        String output = build(INPUT, new ReportConfig("category", List.of("amount", "tax")));

        assertThat(output).isEqualTo(csv(
            "category,row_count,amount_sum,tax_sum",
            "food,2,340.50,2.0",
            "travel,2,1200.00,12"
        ));
    }

    @Test
    void ungrouped_report_should_have_one_row_for_the_whole_file() {
        String output = build(INPUT, new ReportConfig(null, List.of("amount")));

        assertThat(output).isEqualTo(csv("row_count,amount_sum", "4,1540.50"));
    }

    @Test
    void report_without_sum_columns_should_only_count_rows() {
        String output = build(INPUT, new ReportConfig("category", null));

        assertThat(output).isEqualTo(csv("category,row_count", "food,2", "travel,2"));
    }

    @Test
    void ungrouped_report_of_a_header_only_file_should_still_have_its_row() {
        String output = build("category,amount\n", new ReportConfig(null, List.of("amount")));

        assertThat(output).isEqualTo(csv("row_count,amount_sum", "0,0"));
    }

    @Test
    void grouped_report_of_a_header_only_file_should_only_have_its_header() {
        String output = build("category,amount\n", new ReportConfig("category", List.of("amount")));

        assertThat(output).isEqualTo(csv("category,row_count,amount_sum"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidReports")
    void should_fail_the_step_for_an_invalid_report(String label, String input, ReportConfig config) {
        StringWriter writer = new StringWriter();

        assertThatThrownBy(() -> reportBuilder.build(new StringReader(input), writer, config))
            .isInstanceOf(StepFailedException.class);
        assertThat(writer.toString()).isEmpty();
    }

    private String build(String input, ReportConfig config) {
        StringWriter writer = new StringWriter();
        reportBuilder.build(new StringReader(input), writer, config);
        return writer.toString();
    }

    private static String csv(String... lines) {
        return String.join("\r\n", lines) + "\r\n";
    }
}

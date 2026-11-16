package com.ema.workerservice.unit.steps.csv;

import com.ema.shared.steps.ValidateConfig;
import com.ema.workerservice.steps.csv.CsvValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class CsvValidatorTest {
    private static final String VALID_CSV = """
        date,amount,description
        2026-01-01,12.50,coffee
        2026-01-02,40,books
        """;

    private final CsvValidator validator = new CsvValidator();

    private static Stream<Arguments> filesWithOneProblem() {
        ValidateConfig noRules = new ValidateConfig(null, null, null);

        return Stream.of(
            arguments("empty-file", "", noRules),
            arguments("blank-header-name", "date,,amount\n1,2,3\n", noRules),
            arguments("duplicate-header-name", "date,amount,date\n1,2,3\n", noRules),
            arguments("row-with-too-few-fields", "a,b,c\n1,2,3\n4,5\n", noRules),
            arguments("row-with-too-many-fields", "a,b,c\n1,2,3,4\n", noRules),
            arguments("unclosed-quote", "a,b\n1,\"oops\n", noRules),
            arguments("missing-required-column", VALID_CSV, new ValidateConfig(List.of("category"), null, null)),
            arguments("missing-numeric-column", VALID_CSV, new ValidateConfig(null, List.of("total"), null)),
            arguments("non-numeric-value", "date,amount\n2026-01-01,abc\n", new ValidateConfig(null, List.of("amount"), null)),
            arguments("empty-numeric-value", "date,amount\n2026-01-01,\n", new ValidateConfig(null, List.of("amount"), null)),
            arguments("too-many-rows", VALID_CSV, new ValidateConfig(null, null, 1))
        );
    }

    @Test
    void should_return_no_errors_for_a_file_that_meets_every_rule() {
        ValidateConfig config = new ValidateConfig(List.of("date", "amount"), List.of("amount"), 2);

        assertThat(validator.validate(new StringReader(VALID_CSV), config)).isEmpty();
    }

    @Test
    void should_return_no_errors_for_a_header_only_file_with_no_rules() {
        assertThat(validator.validate(new StringReader("date,amount\n"), new ValidateConfig(null, null, null))).isEmpty();
    }

    @Test
    void should_accept_numbers_with_surrounding_spaces_and_signs() {
        String csv = "amount\n 12 \n-3.5\n+4\n1E3\n";

        assertThat(validator.validate(new StringReader(csv), new ValidateConfig(null, List.of("amount"), null))).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("filesWithOneProblem")
    void should_report_exactly_one_error_for_a_file_with_one_problem(String label, String csv, ValidateConfig config) {
        assertThat(validator.validate(new StringReader(csv), config)).hasSize(1);
    }

    @Test
    void should_report_every_problem_in_the_same_file() {
        String csv = "date,amount\n2026-01-01,abc\n2026-01-02\n2026-01-03,xyz\n";
        ValidateConfig config = new ValidateConfig(List.of("category"), List.of("amount"), null);

        assertThat(validator.validate(new StringReader(csv), config)).hasSize(4);
    }

    @Test
    void should_stop_at_the_error_limit() {
        String csv = "amount\n" + "abc\n".repeat(CsvValidator.MAX_ERRORS + 5);

        List<String> errors = validator.validate(new StringReader(csv), new ValidateConfig(null, List.of("amount"), null));

        assertThat(errors).hasSize(CsvValidator.MAX_ERRORS);
    }

    @Test
    void should_leave_a_broken_stream_as_an_io_error_so_the_job_is_retried() {
        assertThatThrownBy(() -> validator.validate(brokenReader(), new ValidateConfig(null, null, null)))
            .isInstanceOf(UncheckedIOException.class);
    }

    private static Reader brokenReader() {
        return new Reader() {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("connection reset");
            }

            @Override
            public void close() {
            }
        };
    }
}

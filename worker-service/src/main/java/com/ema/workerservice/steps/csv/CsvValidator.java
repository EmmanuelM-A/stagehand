package com.ema.workerservice.steps.csv;

import com.ema.shared.steps.ValidateConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a CSV's structure against a validate step's config. Returns the problems found, up to
 * {@link #MAX_ERRORS}, instead of throwing, so the handler decides how to report them.
 * Doesn't close the Reader.
 */
@Component
public class CsvValidator {
    public static final int MAX_ERRORS = 10;

    private static final String ERROR_CODE = "CSV_VALIDATION_FAILED";

    public List<String> validate(Reader reader, ValidateConfig config) {
        CSVParser parser;
        List<String> header;

        try {
            parser = CsvSupport.open(reader, ERROR_CODE);
            header = CsvSupport.headerOrFail(parser, ERROR_CODE);
        } catch (StepFailedException e) {
            return List.of(e.getMessage());
        }

        Errors errors = new Errors();

        checkHeader(header, errors);
        checkRequiredColumns(header, config.requiredColumns(), errors);
        Map<String, Integer> numericColumns = findColumns(header, config.numericColumns(), errors);

        int row = CsvSupport.HEADER_ROW;
        long dataRows = 0;

        try {
            for (CSVRecord record : parser) {
                row++;
                dataRows++;

                if (record.size() != header.size()) {
                    errors.add(CsvSupport.wrongFieldCountMessage(row, header.size(), record.size()));
                    continue;
                }

                for (Map.Entry<String, Integer> column : numericColumns.entrySet()) {
                    String value = record.get(column.getValue());

                    if (CsvSupport.toNumber(value) == null) {
                        errors.add(CsvSupport.notANumberMessage(row, column.getKey(), value));
                    }
                }
            }
        } catch (UncheckedIOException e) {
            if (!CsvSupport.isMalformed(e)) {
                throw e;
            }
            // The parser can't carry on past a malformed row, so checking stops here.
            errors.add(CsvSupport.malformedRowMessage(row + 1));
        }

        if (config.maxRows() != null && dataRows > config.maxRows()) {
            errors.add("The file has " + dataRows + " data rows, more than the maximum of " + config.maxRows());
        }

        return errors.list();
    }

    private void checkHeader(List<String> header, Errors errors) {
        Set<String> seen = new HashSet<>();
        Set<String> reported = new HashSet<>();

        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i);

            if (name == null || name.isBlank()) {
                errors.add("Column " + (i + 1) + " in the header has no name");
            } else if (!seen.add(name) && reported.add(name)) {
                errors.add("Column '" + name + "' appears more than once in the header");
            }
        }
    }

    private void checkRequiredColumns(List<String> header, List<String> requiredColumns, Errors errors) {
        for (String column : requiredColumns) {
            if (!header.contains(column)) {
                errors.add("Required column '" + column + "' is missing");
            }
        }
    }

    // Missing numeric columns are reported here and left out, so the row checks only cover columns that exist.
    private Map<String, Integer> findColumns(List<String> header, List<String> columns, Errors errors) {
        Map<String, Integer> found = new LinkedHashMap<>();

        for (String column : columns) {
            int index = header.indexOf(column);

            if (index < 0) {
                errors.add("Numeric column '" + column + "' is missing");
            } else {
                found.put(column, index);
            }
        }

        return found;
    }

    private static final class Errors {
        private final List<String> messages = new ArrayList<>();

        void add(String message) {
            if (messages.size() < MAX_ERRORS) {
                messages.add(message);
            }
        }

        List<String> list() {
            return List.copyOf(messages);
        }
    }
}

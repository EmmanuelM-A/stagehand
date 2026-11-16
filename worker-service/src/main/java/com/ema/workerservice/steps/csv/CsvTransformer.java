package com.ema.workerservice.steps.csv;

import com.ema.shared.steps.TransformConfig;
import com.ema.shared.steps.TransformOperation;
import com.ema.workerservice.exceptions.StepFailedException;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Applies a transform step's operations to a CSV, streaming one row at a time.
 * Every column an operation names is checked against the header before any row is written.
 * Doesn't close the Reader or Writer.
 */
@Component
public class CsvTransformer {
    private static final String ERROR_CODE = "TRANSFORM_FAILED";

    public void transform(Reader reader, Writer writer, TransformConfig config) {
        CSVParser parser = CsvSupport.open(reader, ERROR_CODE);
        List<String> inputHeader = CsvSupport.headerOrFail(parser, ERROR_CODE);

        List<String> header = new ArrayList<>(inputHeader);
        List<UnaryOperator<List<String>>> rowOperations = new ArrayList<>();

        for (int i = 0; i < config.operations().size(); i++) {
            rowOperations.add(compile(config.operations().get(i), i + 1, header));
        }

        CSVPrinter printer = CsvSupport.print(writer);
        CsvSupport.printRecord(printer, header);

        int row = CsvSupport.HEADER_ROW;

        try {
            for (CSVRecord record : parser) {
                row++;

                if (record.size() != inputHeader.size()) {
                    throw new StepFailedException(
                        CsvSupport.wrongFieldCountMessage(row, inputHeader.size(), record.size()), ERROR_CODE
                    );
                }

                List<String> values = apply(rowOperations, record.toList());

                if (values != null) {
                    CsvSupport.printRecord(printer, values);
                }
            }
        } catch (UncheckedIOException e) {
            CsvSupport.failIfMalformed(e, row + 1, ERROR_CODE);
            throw e;
        }

        CsvSupport.flush(printer);
    }

    // A null result means the row was filtered out.
    private List<String> apply(List<UnaryOperator<List<String>>> rowOperations, List<String> values) {
        List<String> current = values;

        for (UnaryOperator<List<String>> operation : rowOperations) {
            current = operation.apply(current);

            if (current == null) {
                return null;
            }
        }

        return current;
    }

    /**
     * Checks an operation against the header as it stands at that point, updates the header to match
     * the operation's output, and returns what the operation does to each row.
     */
    private UnaryOperator<List<String>> compile(TransformOperation operation, int position, List<String> header) {
        if (operation instanceof TransformOperation.Trim) {
            return values -> values.stream().map(String::strip).toList();
        }

        if (operation instanceof TransformOperation.RenameColumn rename) {
            int index = indexOrFail(header, rename.from(), position, "renameColumn");

            if (!rename.to().equals(rename.from()) && header.contains(rename.to())) {
                throw new StepFailedException(
                    describe(position, "renameColumn") + ": column '" + rename.to() + "' already exists", ERROR_CODE
                );
            }

            header.set(index, rename.to());
            return UnaryOperator.identity();
        }

        if (operation instanceof TransformOperation.FilterRows filter) {
            int index = indexOrFail(header, filter.column(), position, "filterRows");
            return values -> values.get(index).equals(filter.equals()) ? values : null;
        }

        if (operation instanceof TransformOperation.SelectColumns select) {
            List<Integer> indexes = select.columns().stream()
                .map(column -> indexOrFail(header, column, position, "selectColumns"))
                .toList();

            header.clear();
            header.addAll(select.columns());
            return values -> indexes.stream().map(values::get).toList();
        }

        throw new IllegalStateException("Unsupported transform operation: " + operation.getClass().getSimpleName());
    }

    private int indexOrFail(List<String> header, String column, int position, String operationName) {
        int index = header.indexOf(column);

        if (index < 0) {
            throw new StepFailedException(
                describe(position, operationName) + ": column '" + column + "' does not exist", ERROR_CODE
            );
        }

        return index;
    }

    private String describe(int position, String operationName) {
        return "Operation " + position + " (" + operationName + ")";
    }
}

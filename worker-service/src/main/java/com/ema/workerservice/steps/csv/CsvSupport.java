package com.ema.workerservice.steps.csv;

import com.ema.workerservice.exceptions.StepFailedException;
import org.apache.commons.csv.CSVException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.util.List;

/**
 * Shared CSV reading and writing for the step classes. Row numbers in messages count the header as row 1,
 * so they match what the user sees in a spreadsheet. Blank lines are skipped and not counted.
 */
final class CsvSupport {
    static final int HEADER_ROW = 1;

    // Duplicate and blank header names are allowed through so they can be reported with a readable message.
    private static final CSVFormat READ_FORMAT = CSVFormat.DEFAULT.builder()
        .setHeader()
        .setSkipHeaderRecord(true)
        .setDuplicateHeaderMode(DuplicateHeaderMode.ALLOW_ALL)
        .setAllowMissingColumnNames(true)
        .get();

    private static final int MAX_VALUE_PREVIEW = 50;

    private CsvSupport() {}

    // The parser isn't closed by callers, since closing it would close the caller's Reader.
    static CSVParser open(Reader reader, String errorCode) {
        try {
            return READ_FORMAT.parse(reader);
        } catch (IOException e) {
            failIfMalformed(e, HEADER_ROW, errorCode);
            throw new UncheckedIOException(e);
        }
    }

    static CSVPrinter print(Writer writer) {
        try {
            return CSVFormat.DEFAULT.print(writer);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void printRecord(CSVPrinter printer, Iterable<String> values) {
        try {
            printer.printRecord(values);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void flush(CSVPrinter printer) {
        try {
            printer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<String> headerOrFail(CSVParser parser, String errorCode) {
        List<String> header = parser.getHeaderNames();

        if (header.isEmpty()) {
            throw new StepFailedException("The file is empty or has no header row", errorCode);
        }

        return header;
    }

    /**
     * Turns a parsing error into a step failure, since retrying can't fix malformed CSV.
     * Returns normally for any other I/O error, which the caller rethrows so the job is retried.
     */
    static void failIfMalformed(Throwable e, int row, String errorCode) {
        if (isMalformed(e)) {
            throw new StepFailedException(malformedRowMessage(row), errorCode);
        }
    }

    static boolean isMalformed(Throwable e) {
        for (Throwable current = e; current != null; current = current.getCause()) {
            if (current instanceof CSVException) {
                return true;
            }
        }
        return false;
    }

    static String malformedRowMessage(int row) {
        return "Row " + row + ": could not be read as CSV, check its quotes";
    }

    static String wrongFieldCountMessage(int row, int expected, int found) {
        return "Row " + row + ": expected " + expected + " fields, found " + found;
    }

    static String notANumberMessage(int row, String column, String value) {
        if (value.isBlank()) {
            return "Row " + row + ": column '" + column + "' is empty, expected a number";
        }

        return "Row " + row + ": column '" + column + "' has '" + preview(value) + "', expected a number";
    }

    // Returns null when the value isn't a number, so callers can report it in their own way.
    static BigDecimal toNumber(String value) {
        try {
            return new BigDecimal(value.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String preview(String value) {
        return value.length() <= MAX_VALUE_PREVIEW ? value : value.substring(0, MAX_VALUE_PREVIEW) + "...";
    }
}

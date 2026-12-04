package com.ema.workerservice.steps.csv;

import com.ema.shared.steps.ReportConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Summarises a CSV into a report: a row count plus the totals of the sum columns, either for the whole
 * file or for each distinct value of the group by column, sorted by that value.
 * Doesn't close the Reader or Writer.
 */
@Component
public class ReportBuilder {
    private static final String ERROR_CODE = "REPORT_FAILED";

    // Every row of an ungrouped report goes into this one group.
    private static final String NO_GROUP = "";

    public void build(Reader reader, Writer writer, ReportConfig config) {
        CSVParser parser = CsvSupport.open(reader, ERROR_CODE);
        List<String> header = CsvSupport.headerOrFail(parser, ERROR_CODE);

        String groupBy = config.groupBy();
        int groupIndex = groupBy == null ? -1 : indexOrFail(header, groupBy);
        int[] sumIndexes = config.sumColumns().stream().mapToInt(column -> indexOrFail(header, column)).toArray();

        Map<String, Group> groups = new TreeMap<>();

        // An ungrouped report always has its one row, even for a file with no data rows.
        if (groupBy == null) {
            groups.put(NO_GROUP, new Group(sumIndexes.length));
        }

        int row = CsvSupport.HEADER_ROW;

        try {
            for (CSVRecord record : parser) {
                row++;

                if (record.size() != header.size()) {
                    throw new StepFailedException(
                        CsvSupport.wrongFieldCountMessage(row, header.size(), record.size()), ERROR_CODE
                    );
                }

                String key = groupBy == null ? NO_GROUP : record.get(groupIndex);
                Group group = groups.computeIfAbsent(key, ignored -> new Group(sumIndexes.length));
                group.add(readSums(record, row, header, sumIndexes));
            }
        } catch (UncheckedIOException e) {
            CsvSupport.failIfMalformed(e, row + 1, ERROR_CODE);
            throw e;
        }

        CSVPrinter printer = CsvSupport.print(writer);
        CsvSupport.printRecord(printer, reportHeader(groupBy, config.sumColumns()));

        for (Map.Entry<String, Group> entry : groups.entrySet()) {
            List<String> values = new ArrayList<>();

            if (groupBy != null) {
                values.add(entry.getKey());
            }

            values.addAll(entry.getValue().toValues());
            CsvSupport.printRecord(printer, values);
        }

        CsvSupport.flush(printer);
    }

    private BigDecimal[] readSums(CSVRecord record, int row, List<String> header, int[] sumIndexes) {
        BigDecimal[] values = new BigDecimal[sumIndexes.length];

        for (int i = 0; i < sumIndexes.length; i++) {
            String value = record.get(sumIndexes[i]);
            BigDecimal number = CsvSupport.toNumber(value);

            if (number == null) {
                throw new StepFailedException(
                    CsvSupport.notANumberMessage(row, header.get(sumIndexes[i]), value), ERROR_CODE
                );
            }

            values[i] = number;
        }

        return values;
    }

    private List<String> reportHeader(String groupBy, List<String> sumColumns) {
        List<String> names = new ArrayList<>();

        if (groupBy != null) {
            names.add(groupBy);
        }

        names.add("row_count");
        sumColumns.forEach(column -> names.add(column + "_sum"));

        return names;
    }

    private int indexOrFail(List<String> header, String column) {
        int index = header.indexOf(column);

        if (index < 0) {
            throw new StepFailedException("Column '" + column + "' does not exist", ERROR_CODE);
        }

        return index;
    }

    private static final class Group {
        private long rowCount;
        private final BigDecimal[] sums;

        Group(int sumCount) {
            sums = new BigDecimal[sumCount];
            Arrays.fill(sums, BigDecimal.ZERO);
        }

        void add(BigDecimal[] values) {
            rowCount++;

            for (int i = 0; i < sums.length; i++) {
                sums[i] = sums[i].add(values[i]);
            }
        }

        List<String> toValues() {
            List<String> values = new ArrayList<>();
            values.add(Long.toString(rowCount));

            for (BigDecimal sum : sums) {
                values.add(sum.toPlainString());
            }

            return values;
        }
    }
}

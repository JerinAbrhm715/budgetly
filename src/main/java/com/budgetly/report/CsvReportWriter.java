package com.budgetly.report;

import com.budgetly.model.ReportData;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Plain transaction sheet. Amounts are signed (income +, expense -) plain decimals, so SUM() just works. */
public final class CsvReportWriter {

    private CsvReportWriter() { }

    public static void write(ReportData data, Path file) throws IOException {
        try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            out.write('\uFEFF');   // byte-order mark: tells Excel the file is UTF-8 (otherwise symbols/names garble)
            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setHeader("Date", "Type", "Category", "Note", "Amount", "Debt movement")
                    .build();
            try (CSVPrinter printer = new CSVPrinter(out, format)) {
                for (ReportData.Row r : data.rows()) {
                    printer.printRecord(
                            r.date(),
                            r.kind().name().charAt(0) + r.kind().name().substring(1).toLowerCase(),
                            r.category(),
                            safe(r.note()),
                            BigDecimal.valueOf(r.signedMinor(), 2).toPlainString(),
                            r.debtMovement() ? "Yes" : "");
                }
            }
        }
    }

    /**
     * Spreadsheet "formula injection" guard: a note like =HYPERLINK(...) would execute when opened in Excel.
     * Prefixing an apostrophe makes Excel treat it as plain text.
     */
    static String safe(String text) {
        if (text == null || text.isEmpty()) return "";
        char first = text.charAt(0);
        return (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r')
                ? "'" + text : text;
    }
}

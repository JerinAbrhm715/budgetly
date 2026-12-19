package com.budgetly.report;

import com.budgetly.model.CategoryTotal;
import com.budgetly.model.ReportData;
import com.budgetly.model.TxnKind;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportWritersTest {

    private ReportData data;
    private Path dir;

    @BeforeEach
    void setUp(@TempDir Path tmp) {
        dir = tmp;
        data = new ReportData(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 5),
                60_000, 500_000, 120_050, 50_000, 30_000, 419_950,
                List.of(new CategoryTotal(1, "Food & Dining", "#F5A26C", 120_050)),
                List.of(new CategoryTotal(2, "Salary", "#4CD6A0", 500_000)),
                List.of(
                        new ReportData.Row(LocalDate.of(2026, 11, 1), TxnKind.INCOME, "Salary", "November pay", 500_000, false),
                        new ReportData.Row(LocalDate.of(2026, 11, 10), TxnKind.EXPENSE, "Food & Dining", "=HYPERLINK(\"http://evil\")", 120_050, false),
                        new ReportData.Row(LocalDate.of(2026, 11, 15), TxnKind.EXPENSE, "Debt Repayment", "Repaid to Ravi", 50_000, true)),
                25_000, 0, 10_000);
    }

    @Test
    void csvHasBomHeaderSignedAmountsAndInjectionGuard() throws Exception {
        Path file = dir.resolve("r.csv");
        CsvReportWriter.write(data, file);

        byte[] bytes = Files.readAllBytes(file);
        assertEquals(0xEF, bytes[0] & 0xFF);                   // UTF-8 byte-order mark
        assertEquals(0xBB, bytes[1] & 0xFF);
        assertEquals(0xBF, bytes[2] & 0xFF);

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(4, lines.size());                         // header + 3 rows
        assertTrue(lines.get(0).endsWith("Date,Type,Category,Note,Amount,Debt movement"));
        assertTrue(lines.get(1).contains("5000.00"));
        assertTrue(lines.get(2).contains("-1200.50"));         // expense is negative
        assertTrue(lines.get(2).contains("'=HYPERLINK"));      // note can no longer run as a formula
        assertTrue(lines.get(3).endsWith("Yes"));              // debt movement flagged
    }

    @Test
    void excelHasTheFourSheetsWithNumericAmounts() throws Exception {
        Path file = dir.resolve("r.xlsx");
        ExcelReportWriter.write(data, file);

        try (InputStream in = Files.newInputStream(file); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            assertEquals(4, wb.getNumberOfSheets());
            assertEquals("Summary", wb.getSheetName(0));
            assertEquals("Spending", wb.getSheetName(1));
            assertEquals("Income", wb.getSheetName(2));
            assertEquals("Transactions", wb.getSheetName(3));

            Sheet tx = wb.getSheet("Transactions");
            assertEquals(4, tx.getLastRowNum());                   // header (row 0) + 3 rows + total row
            assertEquals(5000.0, tx.getRow(1).getCell(4).getNumericCellValue(), 0.001);
            assertEquals(-1200.5, tx.getRow(2).getCell(4).getNumericCellValue(), 0.001);
            assertEquals("SUM(E2:E4)", tx.getRow(4).getCell(4).getCellFormula());
        }
    }

    @Test
    void pdfIsAValidNonTrivialFile() throws Exception {
        Path file = dir.resolve("r.pdf");
        PdfReportWriter.write(data, file);

        byte[] bytes = Files.readAllBytes(file);
        assertTrue(bytes.length > 2_000);
        assertEquals("%PDF", new String(bytes, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void pdfAndCsvHandleAnEmptyReport() throws Exception {
        ReportData empty = emptyReport();
        Path pdf = dir.resolve("empty.pdf");
        PdfReportWriter.write(empty, pdf);
        assertTrue(Files.size(pdf) > 1_000);

        Path csv = dir.resolve("empty.csv");
        CsvReportWriter.write(empty, csv);
        assertEquals(1, Files.readAllLines(csv, StandardCharsets.UTF_8).size());   // header only
    }

    @Test
    void excelHandlesAnEmptyReport() throws Exception {
        Path xlsx = dir.resolve("empty.xlsx");
        ExcelReportWriter.write(emptyReport(), xlsx);
        try (InputStream in = Files.newInputStream(xlsx); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            assertEquals(4, wb.getNumberOfSheets());
            assertEquals(0, wb.getSheet("Transactions").getLastRowNum());          // header only, no total row
        }
    }

    private ReportData emptyReport() {
        return new ReportData(data.from(), data.to(), data.generatedOn(), 0, 0, 0, 0, 0, 0,
                List.of(), List.of(), List.of(), 0, 0, 0);
    }
}

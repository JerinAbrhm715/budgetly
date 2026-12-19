package com.budgetly.report;

import com.budgetly.model.CategoryTotal;
import com.budgetly.model.ReportData;
import com.budgetly.model.TxnKind;
import com.budgetly.util.Money;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** A4 report: summary cards, cash-flow reconciliation, category breakdowns with share bars, transaction list. */
public final class PdfReportWriter {

    private static final Color INK = new Color(0x1F, 0x23, 0x28);
    private static final Color MUTED = new Color(0x5F, 0x63, 0x68);
    private static final Color LINE = new Color(0xE1, 0xE4, 0xE8);
    private static final Color PANEL = new Color(0xF6, 0xF7, 0xF9);
    private static final Color GREEN = new Color(0x1E, 0x9E, 0x6A);
    private static final Color RED = new Color(0xD6, 0x45, 0x45);
    private static final Color ACCENT = new Color(0x3B, 0x6E, 0xF5);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH);

    private final ReportFonts fonts = ReportFonts.load();

    private PdfReportWriter() { }

    public static void write(ReportData data, Path file) throws IOException {
        new PdfReportWriter().render(data, file);
    }

    // ------------------------------------------------------------------

    private void render(ReportData d, Path file) throws IOException {
        Document doc = new Document(PageSize.A4, 40, 40, 48, 56);
        try (OutputStream out = Files.newOutputStream(file)) {
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new Footer());
            doc.open();

            doc.add(new Paragraph("BUDGETLY", font(9, true, ACCENT)));
            doc.add(new Paragraph("Financial report", font(24, true, INK)));
            Paragraph period = new Paragraph(DATE.format(d.from()) + " \u2013 " + DATE.format(d.to())
                    + "   \u00B7   generated " + DATE.format(d.generatedOn()), font(10, false, MUTED));
            period.setSpacingAfter(14);
            doc.add(period);

            doc.add(summaryCards(d));
            doc.add(section("Cash flow"));
            doc.add(cashFlow(d));

            if (!d.expenseByCategory().isEmpty()) {
                doc.add(section("Spending by category"));
                doc.add(categoryTable(d.expenseByCategory(), d.expenseMinor()));
            }
            if (!d.incomeByCategory().isEmpty()) {
                doc.add(section("Income by category"));
                doc.add(categoryTable(d.incomeByCategory(), d.incomeMinor()));
            }

            doc.add(section("Position on " + DATE.format(d.generatedOn())));
            doc.add(position(d));

            doc.add(section("Transactions (" + d.rows().size() + ")"));
            if (d.rows().isEmpty()) {
                doc.add(new Paragraph("No transactions in this period.", font(10, false, MUTED)));
            } else {
                doc.add(transactions(d));
            }
            doc.close();
        } catch (DocumentException e) {
            throw new IOException("Could not create the PDF: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ blocks

    private PdfPTable summaryCards(ReportData d) throws DocumentException {
        PdfPTable t = new PdfPTable(4);
        t.setWidthPercentage(100);
        t.addCell(card("Income", money(d.incomeMinor()), GREEN));
        t.addCell(card("Spending", money(d.expenseMinor()), RED));
        t.addCell(card("Net savings", money(d.netSavingsMinor()), d.netSavingsMinor() >= 0 ? GREEN : RED));
        t.addCell(card("Closing balance", money(d.closingBalanceMinor()), INK));
        return t;
    }

    private PdfPCell card(String label, String value, Color valueColor) {
        Phrase p = new Phrase();
        p.add(new Chunk(label + "\n", font(8, false, MUTED)));
        p.add(new Chunk(value, font(13, true, valueColor)));
        PdfPCell c = new PdfPCell(p);
        c.setBackgroundColor(PANEL);
        c.setBorderColor(Color.WHITE);
        c.setBorderWidth(3);
        c.setPadding(9);
        return c;
    }

    private PdfPTable cashFlow(ReportData d) throws DocumentException {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{70, 30});
        flowRow(t, "Opening balance on " + DATE.format(d.from()), money(d.openingBalanceMinor()), false, INK);
        flowRow(t, "+ Income", money(d.incomeMinor()), false, GREEN);
        flowRow(t, "- Spending", money(d.expenseMinor()), false, RED);
        if (d.debtCollectedMinor() > 0) flowRow(t, "+ Collected from others (debts)", money(d.debtCollectedMinor()), false, GREEN);
        if (d.debtRepaidMinor() > 0) flowRow(t, "- Repaid to others (debts)", money(d.debtRepaidMinor()), false, RED);
        flowRow(t, "Closing balance on " + DATE.format(d.to()), money(d.closingBalanceMinor()), true, INK);
        return t;
    }

    private void flowRow(PdfPTable t, String label, String value, boolean total, Color valueColor) {
        t.addCell(cell(label, font(10, total, INK), Element.ALIGN_LEFT, total));
        t.addCell(cell(value, font(10, true, valueColor), Element.ALIGN_RIGHT, total));
    }

    private PdfPTable categoryTable(List<CategoryTotal> list, long total) throws DocumentException {
        PdfPTable t = new PdfPTable(4);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{34, 22, 12, 32});
        for (CategoryTotal c : list) {
            double share = total == 0 ? 0 : (double) c.totalMinor() / total;
            t.addCell(cell(c.categoryName(), font(10, false, INK), Element.ALIGN_LEFT, false));
            t.addCell(cell(money(c.totalMinor()), font(10, false, INK), Element.ALIGN_RIGHT, false));
            t.addCell(cell(String.format(Locale.ROOT, "%.1f%%", share * 100), font(9, false, MUTED), Element.ALIGN_RIGHT, false));

            PdfPCell bar = cell("", font(9, false, MUTED), Element.ALIGN_LEFT, false);
            Color color = parseColor(c.colorHex());
            bar.setCellEvent((cell, pos, canvases) -> {           // draws the share bar behind the (empty) cell
                PdfContentByte cb = canvases[PdfPTable.BACKGROUNDCANVAS];
                float usable = pos.getWidth() - 12;
                cb.setColorFill(PANEL);
                cb.rectangle(pos.getLeft() + 6, pos.getBottom() + pos.getHeight() / 2 - 3, usable, 6);
                cb.fill();
                cb.setColorFill(color);
                cb.rectangle(pos.getLeft() + 6, pos.getBottom() + pos.getHeight() / 2 - 3, (float) (usable * share), 6);
                cb.fill();
            });
            t.addCell(bar);
        }
        t.addCell(cell("Total", font(10, true, INK), Element.ALIGN_LEFT, true));
        t.addCell(cell(money(total), font(10, true, INK), Element.ALIGN_RIGHT, true));
        t.addCell(cell("", font(9, false, MUTED), Element.ALIGN_LEFT, true));
        t.addCell(cell("", font(9, false, MUTED), Element.ALIGN_LEFT, true));
        return t;
    }

    private PdfPTable position(ReportData d) throws DocumentException {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{70, 30});
        flowRow(t, "You owe others", money(d.payablesMinor()), false, INK);
        flowRow(t, "Others owe you", money(d.receivablesMinor()), false, INK);
        flowRow(t, "Reserved for planned spending", money(d.reservedMinor()), false, INK);
        return t;
    }

    private PdfPTable transactions(ReportData d) throws DocumentException {
        PdfPTable t = new PdfPTable(4);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{15, 23, 37, 25});
        t.setHeaderRows(1);                                  // repeats on every page

        for (String h : new String[]{"Date", "Category", "Note", "Amount"}) {
            PdfPCell c = new PdfPCell(new Phrase(h, font(9, true, Color.WHITE)));
            c.setBackgroundColor(INK);
            c.setBorder(Rectangle.NO_BORDER);
            c.setPadding(6);
            c.setHorizontalAlignment(h.equals("Amount") ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            t.addCell(c);
        }

        boolean zebra = false;
        for (ReportData.Row r : d.rows()) {
            Color bg = zebra ? PANEL : Color.WHITE;
            zebra = !zebra;
            String note = r.note() == null ? "" : r.note();
            if (r.debtMovement()) note = note.isEmpty() ? "(debt)" : note;
            String amount = (r.kind() == TxnKind.INCOME ? "+" : "-") + money(r.amountMinor());
            t.addCell(row(SHORT.format(r.date()), font(9, false, MUTED), Element.ALIGN_LEFT, bg));
            t.addCell(row(r.category(), font(9, false, INK), Element.ALIGN_LEFT, bg));
            t.addCell(row(note, font(9, false, MUTED), Element.ALIGN_LEFT, bg));
            t.addCell(row(amount, font(9, true, r.kind() == TxnKind.INCOME ? GREEN : RED), Element.ALIGN_RIGHT, bg));
        }
        return t;
    }

    // ------------------------------------------------------------------ small helpers

    private Paragraph section(String title) {
        Paragraph p = new Paragraph(title, font(13, true, INK));
        p.setSpacingBefore(18);
        p.setSpacingAfter(6);
        return p;
    }

    private PdfPCell cell(String text, Font font, int align, boolean topLine) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINE);
        c.setBorderWidth(0.6f);
        if (topLine) {
            c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            c.setBorderColorTop(INK);
        }
        c.setPadding(6);
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell row(String text, Font font, int align, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.NO_BORDER);
        c.setBackgroundColor(bg);
        c.setPadding(5);
        c.setHorizontalAlignment(align);
        return c;
    }

    private Font font(float size, boolean bold, Color color) {
        return new Font(bold ? fonts.bold : fonts.regular, size, Font.NORMAL, color);
    }

    private String money(long minor) {
        String s = Money.format(minor);
        return fonts.unicode ? s : s.replace("\u20B9", "Rs. ");     // built-in fonts cannot draw the rupee sign
    }

    private static Color parseColor(String hex) {
        try {
            return Color.decode(hex);
        } catch (Exception e) {
            return MUTED;
        }
    }

    /** "Budgetly" on the left, "Page N" on the right of every page. */
    private final class Footer extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float y = document.bottom() - 22;
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("Budgetly", font(8, false, MUTED)), document.left(), y, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), font(8, false, MUTED)), document.right(), y, 0);
        }
    }
}

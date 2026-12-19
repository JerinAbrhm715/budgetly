package com.budgetly.report;

import com.lowagie.text.pdf.BaseFont;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * PDF's built-in fonts cannot draw the rupee sign. On Windows we embed Segoe UI (which can);
 * if it is not found we fall back to Helvetica and write "Rs." instead.
 * Tests/other platforms can point to any TTF with -Dbudgetly.report.font=... and -Dbudgetly.report.font.bold=...
 */
final class ReportFonts {

    final BaseFont regular;
    final BaseFont bold;
    final boolean unicode;

    private ReportFonts(BaseFont regular, BaseFont bold, boolean unicode) {
        this.regular = regular;
        this.bold = bold;
        this.unicode = unicode;
    }

    static ReportFonts load() {
        try {
            Path reg = find("budgetly.report.font", "segoeui.ttf");
            Path bld = find("budgetly.report.font.bold", "segoeuib.ttf");
            if (reg != null && bld != null) {
                return new ReportFonts(
                        BaseFont.createFont(reg.toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED),
                        BaseFont.createFont(bld.toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED), true);
            }
        } catch (Exception ignored) {
            // fall through to the built-in fonts
        }
        try {
            return new ReportFonts(
                    BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED),
                    BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED), false);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load PDF fonts", e);
        }
    }

    private static Path find(String property, String windowsFile) {
        String override = System.getProperty(property);
        if (override != null && Files.isRegularFile(Path.of(override))) return Path.of(override);
        String windir = System.getenv("WINDIR");
        if (windir != null) {
            Path p = Path.of(windir, "Fonts", windowsFile);
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }
}

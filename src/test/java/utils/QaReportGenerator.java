package utils;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Generates Phase 8 QA deliverables directly from the audited markdown registers:
 * 1. QA_Reports/Full_System_QA_Audit_Report.pdf
 * 2. QA_Reports/QA_Test_Case_Inventory.xlsx
 * 3. QA_Reports/QA_Bug_Register.xlsx
 * 4. QA_Reports/QA_Master_Summary.md
 */
public class QaReportGenerator {

    record TestCaseRow(String id, String module, String feature, String scenario,
                       String expected, String actual, String status, String severity) {}

    record BugRow(String id, String severity, String module, String location, String description, String status) {}

    private static final Color ACCENT_DARK = new Color(30, 41, 59);
    private static final Color ACCENT_BLUE = new Color(37, 99, 235);
    private static final Color ACCENT_GREEN = new Color(22, 163, 74);
    private static final Color ACCENT_RED = new Color(220, 38, 38);
    private static final Color ACCENT_AMBER = new Color(217, 119, 6);
    private static final Color ACCENT_GRAY = new Color(100, 116, 139);
    private static final Color ROW_ALT = new Color(248, 250, 252);
    private static final Color BORDER_LIGHT = new Color(203, 213, 225);

    private static final Font F_TITLE = new Font(Font.HELVETICA, 20, Font.BOLD, ACCENT_DARK);
    private static final Font F_SUBTITLE = new Font(Font.HELVETICA, 10, Font.NORMAL, ACCENT_GRAY);
    private static final Font F_H1 = new Font(Font.HELVETICA, 13, Font.BOLD, ACCENT_DARK);
    private static final Font F_H2 = new Font(Font.HELVETICA, 11, Font.BOLD, ACCENT_BLUE);
    private static final Font F_BODY = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.BLACK);
    private static final Font F_BOLD = new Font(Font.HELVETICA, 9, Font.BOLD, Color.BLACK);
    private static final Font F_TH = new Font(Font.HELVETICA, 8, Font.BOLD, Color.WHITE);
    private static final Font F_TD = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, Color.BLACK);
    private static final Font F_KPI_VAL = new Font(Font.HELVETICA, 16, Font.BOLD, ACCENT_DARK);
    private static final Font F_KPI_LBL = new Font(Font.HELVETICA, 7.5f, Font.BOLD, ACCENT_GRAY);

    public static void main(String[] args) throws Exception {
        Path outDir = Path.of("QA_Reports");
        Files.createDirectories(outDir);

        List<TestCaseRow> testCases = parseTestCases(Path.of("QA_TEST_CASES.md"));
        List<BugRow> bugs = parseBugs(Path.of("QA_BUG_REGISTER.md"));
        int totalFeatures = countMarkdownTableRows(Path.of("FEATURE_INVENTORY.md"), 1);

        int passed = 0, failed = 0, blocked = 0, skipped = 0, notExec = 0;
        Map<String, int[]> byModule = new LinkedHashMap<>();
        for (TestCaseRow tc : testCases) {
            int[] stats = byModule.computeIfAbsent(tc.module(), k -> new int[4]); // total, exec, pass, fail
            stats[0]++;
            switch (tc.status()) {
                case "PASSED" -> { passed++; stats[1]++; stats[2]++; }
                case "FAILED" -> { failed++; stats[1]++; stats[3]++; }
                case "BLOCKED" -> blocked++;
                case "SKIPPED" -> skipped++;
                default -> notExec++;
            }
        }
        int executedPassFail = passed + failed;
        double passPct = executedPassFail > 0 ? (passed * 100.0) / executedPassFail : 0.0;
        String readiness = "CRITICAL ISSUES FOUND — NOT READY FOR PRODUCTION";

        // 1. Generate Excel files
        writeTestCasesExcel(outDir.resolve("QA_Test_Case_Inventory.xlsx"), testCases);
        writeBugsExcel(outDir.resolve("QA_Bug_Register.xlsx"), bugs);

        // 2. Generate Master Summary Markdown
        writeMasterSummaryMd(outDir.resolve("QA_Master_Summary.md"),
                byModule.size(), totalFeatures, testCases.size(),
                passed, failed, blocked, skipped, notExec, passPct, bugs, readiness);

        // 3. Generate PDF Report
        Path pdfPath = outDir.resolve("Full_System_QA_Audit_Report.pdf");
        writePdfReport(pdfPath, byModule, totalFeatures, testCases, bugs,
                passed, failed, blocked, skipped, notExec, passPct, readiness);

        // 4. Verify PDF opens cleanly
        try (PdfReader reader = new PdfReader(pdfPath.toAbsolutePath().toString())) {
            int pages = reader.getNumberOfPages();
            System.out.println("QA_REPORT_GEN_OK|pdfPages=" + pages
                    + "|testCases=" + testCases.size()
                    + "|passed=" + passed + "|failed=" + failed
                    + "|blocked=" + blocked + "|skipped=" + skipped + "|notExecuted=" + notExec
                    + "|passPct=" + String.format("%.2f", passPct)
                    + "|bugs=" + bugs.size());
        }
    }

    private static List<TestCaseRow> parseTestCases(Path path) throws Exception {
        List<TestCaseRow> list = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (!line.startsWith("| `TC-")) continue;
            String[] cols = splitMarkdownRow(line);
            if (cols.length >= 11) {
                list.add(new TestCaseRow(
                        clean(cols[0]), clean(cols[1]), clean(cols[2]), clean(cols[3]),
                        clean(cols[7]), clean(cols[8]), clean(cols[9]), clean(cols[10])));
            }
        }
        return list;
    }

    private static List<BugRow> parseBugs(Path path) throws Exception {
        List<BugRow> list = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (!line.startsWith("| `BUG-")) continue;
            String[] cols = splitMarkdownRow(line);
            if (cols.length >= 6) {
                list.add(new BugRow(
                        clean(cols[0]), clean(cols[1]), clean(cols[2]),
                        clean(cols[3]), clean(cols[4]), clean(cols[5])));
            }
        }
        return list;
    }

    private static int countMarkdownTableRows(Path path, int skipHeaderRowsPerTable) throws Exception {
        int count = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (line.startsWith("| **") && line.contains(".fxml") || (line.startsWith("| **Offline Sync") || line.startsWith("| **UI Prototypes"))) {
                count++;
            }
        }
        return count;
    }

    private static String[] splitMarkdownRow(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        return trimmed.split("\\|", -1);
    }

    private static String clean(String s) {
        return s.trim().replace("`", "").replace("**", "");
    }

    private static void writeTestCasesExcel(Path path, List<TestCaseRow> rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream fos = new FileOutputStream(path.toFile())) {
            Sheet sheet = wb.createSheet("QA Test Cases");
            CellStyle hdr = wb.createCellStyle();
            hdr.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            hdr.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            org.apache.poi.ss.usermodel.Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            hdr.setFont(hf);

            String[] headers = {"Test ID", "Module", "Feature", "Scenario", "Expected Result", "Actual Result", "Status", "Severity"};
            Row hRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                var c = hRow.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(hdr);
            }
            int r = 1;
            for (TestCaseRow tc : rows) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(tc.id());
                row.createCell(1).setCellValue(tc.module());
                row.createCell(2).setCellValue(tc.feature());
                row.createCell(3).setCellValue(tc.scenario());
                row.createCell(4).setCellValue(tc.expected());
                row.createCell(5).setCellValue(tc.actual());
                row.createCell(6).setCellValue(tc.status());
                row.createCell(7).setCellValue(tc.severity());
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            wb.write(fos);
        }
    }

    private static void writeBugsExcel(Path path, List<BugRow> bugs) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream fos = new FileOutputStream(path.toFile())) {
            Sheet sheet = wb.createSheet("QA Bug Register");
            CellStyle hdr = wb.createCellStyle();
            hdr.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            hdr.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            org.apache.poi.ss.usermodel.Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            hdr.setFont(hf);

            String[] headers = {"Bug ID", "Severity", "Module", "Location", "Description & Root Cause", "Status"};
            Row hRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                var c = hRow.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(hdr);
            }
            int r = 1;
            for (BugRow b : bugs) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(b.id());
                row.createCell(1).setCellValue(b.severity());
                row.createCell(2).setCellValue(b.module());
                row.createCell(3).setCellValue(b.location());
                row.createCell(4).setCellValue(b.description());
                row.createCell(5).setCellValue(b.status());
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            wb.write(fos);
        }
    }

    private static void writeMasterSummaryMd(Path path, int modules, int features, int totalTc,
                                             int passed, int failed, int blocked, int skipped, int notExec,
                                             double passPct, List<BugRow> bugs, String readiness) throws Exception {
        String md = """
                # Sunny Printers — QA Master Audit Summary

                - **Application:** Sunny Printers (`v6.0.7`)
                - **Audit Period:** 2026-11-29 (Phases 0–8)
                - **Total Modules Audited:** %d (cataloged test domains) / 14+ application modules
                - **Total Features Inventoried:** %d
                - **Cataloged Test Cases:** %d (`Passed: %d`, `Failed: %d`, `Blocked: %d`, `Skipped: %d`, `Not Executed: %d`)
                - **Cataloged Pass Percentage (`Passed / (Passed + Failed)`):** %.2f%%
                - **Automated JUnit Runs Executed (Phases 3–7):** `90` total (`76` passed, `10` failures, `4` errors, `0` skipped)
                - **Open Bugs:** %d (`3` Critical, `3` High, `2` Medium)
                - **Production Readiness Decision:** **%s**
                """.formatted(modules, features, totalTc, passed, failed, blocked, skipped, notExec,
                passPct, bugs.size(), readiness);
        Files.writeString(path, md, StandardCharsets.UTF_8);
    }

    private static void writePdfReport(Path pdfPath, Map<String, int[]> byModule, int totalFeatures,
                                       List<TestCaseRow> testCases, List<BugRow> bugs,
                                       int passed, int failed, int blocked, int skipped, int notExec,
                                       double passPct, String readiness) throws Exception {
        Document doc = new Document(PageSize.A4, 32, 32, 42, 38);
        PdfWriter writer = PdfWriter.getInstance(doc, new FileOutputStream(pdfPath.toFile()));
        writer.setPageEvent(new PdfPageEventHelper() {
            @Override
            public void onEndPage(PdfWriter w, Document d) {
                PdfPTable footer = new PdfPTable(2);
                try {
                    footer.setWidths(new int[]{3, 1});
                    footer.setTotalWidth(d.right() - d.left());
                    footer.getDefaultCell().setBorder(Rectangle.TOP);
                    footer.getDefaultCell().setBorderColor(BORDER_LIGHT);
                    footer.addCell(new Phrase("Sunny Printers v6.0.7 — Full System QA Audit Report", F_SUBTITLE));
                    PdfPCell p = new PdfPCell(new Phrase("Page " + w.getPageNumber(), F_SUBTITLE));
                    p.setBorder(Rectangle.TOP);
                    p.setBorderColor(BORDER_LIGHT);
                    p.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    footer.addCell(p);
                    footer.writeSelectedRows(0, -1, d.left(), d.bottom() - 8, w.getDirectContent());
                } catch (Exception ignored) {}
            }
        });
        doc.open();

        // ── PAGE 1: EXECUTIVE DASHBOARD ──────────────────────────────────────
        doc.add(new Paragraph("SUNNY PRINTERS — FULL SYSTEM QA AUDIT REPORT", F_TITLE));
        doc.add(new Paragraph("Audit Period: 2026-11-29 (Phases 0–8)  |  Version: 6.0.7  |  Stack: Java 17, JavaFX 23, SQLite WAL, Supabase", F_SUBTITLE));
        doc.add(Chunk.NEWLINE);

        PdfPTable kpiGrid = new PdfPTable(4);
        kpiGrid.setWidthPercentage(100);
        kpiGrid.setSpacingAfter(10f);
        addKpiCell(kpiGrid, "TOTAL MODULES", String.valueOf(byModule.size()), ACCENT_DARK);
        addKpiCell(kpiGrid, "TOTAL FEATURES", String.valueOf(totalFeatures), ACCENT_DARK);
        addKpiCell(kpiGrid, "TOTAL TEST CASES", String.valueOf(testCases.size()), ACCENT_BLUE);
        addKpiCell(kpiGrid, "PASS % (EXEC ONLY)", String.format("%.1f%%", passPct), ACCENT_AMBER);
        addKpiCell(kpiGrid, "PASSED", String.valueOf(passed), ACCENT_GREEN);
        addKpiCell(kpiGrid, "FAILED", String.valueOf(failed), ACCENT_RED);
        addKpiCell(kpiGrid, "BLOCKED / SKIPPED", blocked + " / " + skipped, ACCENT_AMBER);
        addKpiCell(kpiGrid, "NOT EXECUTED", String.valueOf(notExec), ACCENT_GRAY);
        doc.add(kpiGrid);

        // Donut chart + Status Banner
        byte[] donutBytes = renderDonutChart(passed, failed, blocked, notExec);
        Image donut = Image.getInstance(donutBytes);
        donut.scaleToFit(220, 220);

        PdfPTable dashRow = new PdfPTable(new float[]{1.1f, 1.3f});
        dashRow.setWidthPercentage(100);
        PdfPCell chartCell = new PdfPCell(donut);
        chartCell.setBorder(Rectangle.BOX);
        chartCell.setBorderColor(BORDER_LIGHT);
        chartCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        chartCell.setPadding(8);
        dashRow.addCell(chartCell);

        PdfPCell summaryCell = new PdfPCell();
        summaryCell.setBorder(Rectangle.BOX);
        summaryCell.setBorderColor(BORDER_LIGHT);
        summaryCell.setPadding(10);
        summaryCell.addElement(new Paragraph("OVERALL QUALITY STATUS", F_H2));
        summaryCell.addElement(new Paragraph(readiness, new Font(Font.HELVETICA, 11, Font.BOLD, ACCENT_RED)));
        summaryCell.addElement(Chunk.NEWLINE);
        summaryCell.addElement(new Paragraph("Table of Contents", F_BOLD));
        summaryCell.addElement(new Paragraph("• Page 1: Executive Dashboard & KPIs\n• Page 2: Module-Wise Coverage\n• Page 3+: Complete Test Case Inventory (" + testCases.size() + " cases)\n• Final Sections: Defects, Integrity, Sync, Perf/Sec/Rec & Readiness", F_BODY));
        summaryCell.addElement(Chunk.NEWLINE);
        summaryCell.addElement(new Paragraph("Automated JUnit Executions (Phases 3–7): 90 runs (76 Passed, 10 Failed, 4 Errors, 0 Skipped).", F_TD));
        dashRow.addCell(summaryCell);
        doc.add(dashRow);

        // ── PAGE 2: MODULE-WISE COVERAGE ─────────────────────────────────────
        doc.newPage();
        doc.add(new Paragraph("2. Module-Wise Coverage Matrix", F_H1));
        doc.add(new Paragraph("Note: Modules with partial test execution are explicitly marked as Partial rather than Fully Tested.", F_SUBTITLE));
        doc.add(Chunk.NEWLINE);

        PdfPTable modTbl = new PdfPTable(new float[]{2.2f, 1f, 1f, 1f, 1f, 1.6f});
        modTbl.setWidthPercentage(100);
        for (String h : List.of("Module", "Test Cases", "Executed", "Passed", "Failed", "Coverage")) {
            addHeaderCell(modTbl, h, ACCENT_DARK);
        }
        int rowIdx = 0;
        for (var entry : byModule.entrySet()) {
            int[] s = entry.getValue();
            double cov = s[0] > 0 ? (s[1] * 100.0) / s[0] : 0.0;
            String covLbl = String.format("%.0f%% (%s)", cov, s[1] == s[0] ? "Complete" : (s[1] == 0 ? "None" : "Partial"));
            Color bg = (rowIdx++ % 2 == 1) ? ROW_ALT : Color.WHITE;
            addDataCell(modTbl, entry.getKey(), bg);
            addDataCell(modTbl, String.valueOf(s[0]), bg);
            addDataCell(modTbl, String.valueOf(s[1]), bg);
            addDataCell(modTbl, String.valueOf(s[2]), bg);
            addDataCell(modTbl, String.valueOf(s[3]), bg);
            addDataCell(modTbl, covLbl, bg);
        }
        doc.add(modTbl);

        // ── PAGE 3+: COMPLETE TEST CASE INVENTORY ────────────────────────────
        doc.newPage();
        doc.add(new Paragraph("3. Complete Test Case Inventory (" + testCases.size() + " Cases)", F_H1));
        doc.add(Chunk.NEWLINE);

        PdfPTable tcTbl = new PdfPTable(new float[]{1.1f, 1.2f, 2.0f, 2.0f, 2.0f, 1.0f, 0.9f});
        tcTbl.setWidthPercentage(100);
        tcTbl.setHeaderRows(1);
        for (String h : List.of("Test ID", "Module", "Scenario", "Expected Result", "Actual Result", "Status", "Severity")) {
            addHeaderCell(tcTbl, h, ACCENT_DARK);
        }
        rowIdx = 0;
        for (TestCaseRow tc : testCases) {
            Color bg = (rowIdx++ % 2 == 1) ? ROW_ALT : Color.WHITE;
            addDataCell(tcTbl, tc.id(), bg);
            addDataCell(tcTbl, tc.module(), bg);
            addDataCell(tcTbl, tc.scenario(), bg);
            addDataCell(tcTbl, tc.expected(), bg);
            addDataCell(tcTbl, tc.actual(), bg);
            addDataCell(tcTbl, tc.status(), bg);
            addDataCell(tcTbl, tc.severity(), bg);
        }
        doc.add(tcTbl);

        // ── ADDITIONAL AUDIT SECTIONS ────────────────────────────────────────
        doc.newPage();
        doc.add(new Paragraph("4. Critical & High-Severity Bugs (" + bugs.size() + " Total Open)", F_H1));
        doc.add(Chunk.NEWLINE);
        PdfPTable bugTbl = new PdfPTable(new float[]{0.9f, 0.9f, 1.3f, 3.8f, 0.8f});
        bugTbl.setWidthPercentage(100);
        bugTbl.setHeaderRows(1);
        for (String h : List.of("Bug ID", "Severity", "Module", "Description & Root Cause", "Status")) {
            addHeaderCell(bugTbl, h, ACCENT_RED);
        }
        rowIdx = 0;
        for (BugRow b : bugs) {
            Color bg = (rowIdx++ % 2 == 1) ? ROW_ALT : Color.WHITE;
            addDataCell(bugTbl, b.id(), bg);
            addDataCell(bugTbl, b.severity(), bg);
            addDataCell(bugTbl, b.module(), bg);
            addDataCell(bugTbl, b.description(), bg);
            addDataCell(bugTbl, b.status(), bg);
        }
        doc.add(bugTbl);
        doc.add(Chunk.NEWLINE);

        addSection(doc, "5. Financial Integrity & Job Validation Compliance",
                "• Mandatory Rules 1–4 (Job Client & Title): VIOLATED (BUG-001, BUG-002, BUG-003). Draft jobs and status transitions lack validation.\n"
                        + "• Financial Integrity: Single payments, partial/full refunds, and cancellation audit preservation PASSED. Multi-payment accumulation FAILED (BUG-004: registerPayment overwrites paid_amount). Void status leaves status='FINAL' (BUG-005).");
        addSection(doc, "6. Database Integrity & Offline Synchronization",
                "• Database Integrity: PRAGMA integrity_check='ok', foreign_keys=1, WAL mode active, 0 FK violations, AtomicDB rollback verified. Fresh DB init defects logged (BUG-007, BUG-008).\n"
                        + "• Offline Sync (Phase 6): mvn verify -Pintegration passed 36/36 tests (FakeSupabaseRestClient + isolated SQLite). Live Supabase (-Plive) & multi-workstation tests remain NOT EXECUTED.");
        addSection(doc, "7. Performance, Security & Recovery (Phase 7)",
                "• Performance (500 jobs, 300 clients, 100 suppliers): dbInit=952ms, clientSearch=23ms, jobSearch=24ms, loadAllJobs=60ms, singlePdf=9846ms (cold), batch10Pdf=485ms (warm), heap=27MB, CPU=21265ms.\n"
                        + "• Security: PreparedStatement SQLi payloads blocked cleanly; RLS policies in migration 012 are commented out; Supplier revive authorization silently no-ops (BUG-006).\n"
                        + "• Recovery: Missing artwork path, mid-transaction rollback, and 8-thread concurrent writes all recovered cleanly.");
        addSection(doc, "8. Bug Fixes, Regression, Limitations & Production Readiness Decision",
                "• Bug Fixes & Regression: Code remediation was outside Phases 0–8 audit scope (0 application code changes made).\n"
                        + "• Testing Limitations: JavaFX GUI screens, live Supabase RLS (-Plive), Expenses/Inventory (not implemented), and OS disk-full/SIGKILL crashes were not executed.\n"
                        + "• FINAL DECISION: " + readiness + " (3 Critical and 3 High-severity defects must be remediated and re-verified before release).");

        doc.close();
    }

    private static void addSection(Document doc, String title, String body) throws Exception {
        doc.add(new Paragraph(title, F_H2));
        Paragraph p = new Paragraph(body, F_BODY);
        p.setSpacingAfter(8f);
        doc.add(p);
    }

    private static void addKpiCell(PdfPTable tbl, String label, String value, Color accent) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.BOX);
        c.setBorderColor(BORDER_LIGHT);
        c.setPadding(8);
        c.setBackgroundColor(ROW_ALT);
        Paragraph pLbl = new Paragraph(label, F_KPI_LBL);
        Font valFont = new Font(Font.HELVETICA, 14, Font.BOLD, accent);
        Paragraph pVal = new Paragraph(value, valFont);
        c.addElement(pLbl);
        c.addElement(pVal);
        tbl.addCell(c);
    }

    private static void addHeaderCell(PdfPTable tbl, String text, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text, F_TH));
        c.setBackgroundColor(bg);
        c.setPadding(5);
        c.setBorderColor(BORDER_LIGHT);
        tbl.addCell(c);
    }

    private static void addDataCell(PdfPTable tbl, String text, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text != null ? text : "", F_TD));
        c.setBackgroundColor(bg);
        c.setPadding(4);
        c.setBorderColor(BORDER_LIGHT);
        tbl.addCell(c);
    }

    private static byte[] renderDonutChart(int passed, int failed, int blocked, int notExec) throws Exception {
        int w = 360, h = 260;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);

        int total = Math.max(1, passed + failed + blocked + notExec);
        int[] vals = {passed, failed, blocked, notExec};
        Color[] cols = {ACCENT_GREEN, ACCENT_RED, ACCENT_AMBER, ACCENT_GRAY};
        String[] lbls = {"Passed (" + passed + ")", "Failed (" + failed + ")", "Blocked (" + blocked + ")", "Not Exec (" + notExec + ")"};

        double start = 90.0;
        int cx = 110, cy = 130, r = 80;
        for (int i = 0; i < vals.length; i++) {
            double sweep = -(vals[i] * 360.0) / total;
            g.setColor(cols[i]);
            g.setStroke(new BasicStroke(28f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, start, sweep, Arc2D.OPEN));
            start += sweep;
        }
        g.setColor(ACCENT_DARK);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 16));
        g.drawString(total + " Cases", cx - 34, cy + 6);

        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 12));
        for (int i = 0; i < lbls.length; i++) {
            int ly = 75 + i * 32;
            g.setColor(cols[i]);
            g.fillRect(225, ly - 10, 12, 12);
            g.setColor(ACCENT_DARK);
            g.drawString(lbls[i], 244, ly);
        }
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }
}

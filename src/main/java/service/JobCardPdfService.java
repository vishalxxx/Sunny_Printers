package service;

import com.lowagie.text.Document;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;

import model.Binding;
import model.CtpPlate;
import model.Job;
import model.JobCard;
import model.JobItem;
import model.Lamination;
import model.Paper;
import model.Printing;
import repository.BindingItemRepository;
import repository.CtpItemRepository;
import repository.LaminationItemRepository;
import repository.PaperItemRepository;
import repository.PrintingItemRepository;
import utils.CompanyProfile;
import utils.DownloadTracker;

import java.awt.*;
import java.awt.font.TextLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates an A4 print-ready Job Card PDF matching the physical press-floor Job Card format.
 * Uses OpenPDF {@code createGraphicsShapes} with Java AWT {@link Graphics2D} so that
 * Devanagari (Hindi) conjuncts and matras are shaped accurately by the OS/JDK text shaper
 * and embedded as crisp vector outlines.
 */
public class JobCardPdfService {

    private static final float PAGE_W = PageSize.A4.getWidth();   // 595 pt
    private static final float PAGE_H = PageSize.A4.getHeight();  // 842 pt

    private static final Color C_BLACK  = new Color(20, 20, 20);
    private static final Color C_DARK   = new Color(45, 45, 45);
    private static final Color C_MUTED  = new Color(110, 110, 110);
    private static final Color C_LINE   = new Color(130, 130, 130);

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record BatchEntry(Job job, JobCard card, List<JobItem> items, String clientName) {}

    /**
     * Generates a single multi-page A4 PDF containing all selected job cards (one card per page)
     * so they can all be printed at once.
     */
    public File generateBatch(List<BatchEntry> entries, String companyLogoPath, boolean hindi) {
        if (entries == null || entries.isEmpty()) return null;
        try {
            File dir = Path.of(System.getProperty("user.home"), ".sunnyprinters", "job_cards").toFile();
            dir.mkdirs();
            String langTag = hindi ? "HI" : "EN";
            File out = new File(dir, "JC_BATCH_" + entries.size() + "_" + langTag + "_" + System.currentTimeMillis() + ".pdf");

            Document doc = new Document(PageSize.A4, 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(doc, new FileOutputStream(out));
            doc.open();

            PdfContentByte cb = writer.getDirectContent();
            for (int i = 0; i < entries.size(); i++) {
                if (i > 0) doc.newPage();
                BatchEntry entry = entries.get(i);
                Graphics2D g2 = cb.createGraphicsShapes(PAGE_W, PAGE_H);
                try {
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                    drawPhysicalJobCard(g2, entry.job(), entry.card(), entry.items(), entry.clientName(), hindi);
                } finally {
                    g2.dispose();
                }
            }

            doc.close();
            try {
                DownloadTracker.registerExportedFile(out, "JOB_CARD");
            } catch (IllegalStateException ignored) {}
            return out;
        } catch (Exception e) {
            LoggerService.error("JobCardPdfService: Batch PDF generation failed: " + e.getMessage(), getClass(), e);
            throw new RuntimeException("Batch Job Card PDF generation failed", e);
        }
    }

    public File generate(Job job, JobCard card, List<JobItem> items,
                         String clientName, String companyLogoPath) {
        return generate(job, card, items, clientName, companyLogoPath, true);
    }

    public File generate(Job job, JobCard card, List<JobItem> items,
                         String clientName, String companyLogoPath, boolean hindi) {
        try {
            File dir = Path.of(System.getProperty("user.home"), ".sunnyprinters", "job_cards").toFile();
            dir.mkdirs();
            String langTag = hindi ? "HI" : "EN";
            File out = new File(dir, "JC_" + card.getJobCardNumber().replace("/", "-") + "_" + langTag + "_" + System.currentTimeMillis() + ".pdf");

            Document doc = new Document(PageSize.A4, 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(doc, new FileOutputStream(out));
            doc.open();

            PdfContentByte cb = writer.getDirectContent();
            Graphics2D g2 = cb.createGraphicsShapes(PAGE_W, PAGE_H);
            try {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                drawPhysicalJobCard(g2, job, card, items, clientName, hindi);
            } finally {
                g2.dispose();
            }

            doc.close();
            try {
                DownloadTracker.registerExportedFile(out, "JOB_CARD");
            } catch (IllegalStateException ignored) {}
            return out;
        } catch (Exception e) {
            LoggerService.error("JobCardPdfService: PDF generation failed: " + e.getMessage(), getClass(), e);
            throw new RuntimeException("Job Card PDF generation failed", e);
        }
    }

    // ── Vector Drawing matching Physical Job Card ─────────────────────────────

    private void drawPhysicalJobCard(Graphics2D g, Job job, JobCard card,
                                     List<JobItem> items, String clientName, boolean hi) {

        Printing printing = null;
        Paper paper = null;
        CtpPlate ctp = null;
        java.util.List<Binding> bindings = new java.util.ArrayList<>();
        java.util.List<Lamination> laminations = new java.util.ArrayList<>();
        PrintingItemRepository pir = new PrintingItemRepository();
        PaperItemRepository paperRepo = new PaperItemRepository();
        CtpItemRepository ctpRepo = new CtpItemRepository();
        BindingItemRepository bindingRepo = new BindingItemRepository();
        LaminationItemRepository lamRepo = new LaminationItemRepository();
        if (items != null) {
            for (JobItem ji : items) {
                if (printing == null && "Printing".equalsIgnoreCase(ji.getType())) {
                    printing = pir.findByJobItemUuid(ji.getUuid());
                } else if (paper == null && "Paper".equalsIgnoreCase(ji.getType())) {
                    paper = paperRepo.findByJobItemUuid(ji.getUuid());
                } else if (ctp == null && "CTP".equalsIgnoreCase(ji.getType())) {
                    ctp = ctpRepo.findByJobItemUuid(ji.getUuid());
                } else if ("Binding".equalsIgnoreCase(ji.getType())) {
                    Binding b = bindingRepo.findByJobItemUuid(ji.getUuid());
                    if (b != null) bindings.add(b);
                } else if ("Lamination".equalsIgnoreCase(ji.getType())) {
                    Lamination l = lamRepo.findByJobItemUuid(ji.getUuid());
                    if (l != null) laminations.add(l);
                }
            }
        }

        // Fonts: Nirmala UI supports both Devanagari and Latin cleanly on Windows
        String fontFamily = resolveFontFamily();
        Font fBless   = new Font(fontFamily, Font.BOLD, 12);
        Font fTitle   = new Font(fontFamily, Font.BOLD, 28);
        Font fCompany = new Font(fontFamily, Font.PLAIN, 9);
        Font fMeta    = new Font(fontFamily, Font.BOLD, 10);
        Font fLabel   = new Font(fontFamily, Font.BOLD, 11);
        Font fValue   = new Font(fontFamily, Font.PLAIN, 11);
        Font fSection = new Font(fontFamily, Font.BOLD, 13);
        Font fSmall   = new Font(fontFamily, Font.BOLD, 9);

        // Outer Frame (A4 with clean 32pt margins)
        int margin = 32;
        int boxX = margin;
        int boxY = margin;
        int boxW = (int) PAGE_W - 2 * margin;   // 531 pt
        int boxH = (int) PAGE_H - 2 * margin;   // 778 pt

        g.setColor(C_BLACK);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRect(boxX, boxY, boxW, boxH);

        int padX = 20;
        int leftX = boxX + padX;
        int rightX = boxX + boxW - padX;
        int innerW = rightX - leftX;

        // ── 1. HEADER ─────────────────────────────────────────────────────────
        int y = boxY + 28;
        drawLeft(g, hi ? "श्री गणेशाय नमः" : "Shri Ganeshaya Namah", fBless, C_BLACK, leftX, y);
        drawCentered(g, "JOB CARD", fTitle, C_BLACK, boxX + boxW / 2, y + 8);
        drawRight(g, hi ? "जय माता दी" : "Jai Mata Di", fBless, C_BLACK, rightX, y);

        y += 22;
        drawCentered(g, CompanyProfile.getName(), fCompany, C_MUTED, boxX + boxW / 2, y);

        // Card No (= Job No) & Date row
        y += 24;
        String cardNoStr = !isBlank(job.getJobNo()) ? job.getJobNo().trim() : nvl(card.getJobCardNumber());
        String leftMeta  = (hi ? "जॉब कार्ड नं. : " : "Job Card No.: ") + cardNoStr;
        drawLeft(g, leftMeta, fMeta, C_BLACK, leftX, y);

        String dateStr = card.getCardDate() != null ? DATE_FMT.format(card.getCardDate())
                : (job.getJobDate() != null ? DATE_FMT.format(job.getJobDate()) : "");
        drawRight(g, (hi ? "दिनांक / Date : " : "Date : ") + dateStr, fMeta, C_BLACK, rightX, y);

        // Header divider line
        y += 10;
        g.setColor(C_BLACK);
        g.setStroke(new BasicStroke(1.2f));
        g.drawLine(boxX, y, boxX + boxW, y);

        // ── 2. MAIN FORM ROWS (fill-in-the-blank underline style) ─────────────
        int rowStep = 38;
        y += 32;

        // Row 1: Client Name
        drawFieldLine(g, hi ? "क्लाइंट नाम" : "Client Name", nvlBlank(clientName),
                fLabel, fValue, leftX, rightX, y);
        y += rowStep;

        // Row 2: Job Name
        drawFieldLine(g, hi ? "जॉब का नाम" : "Job Name", nvlBlank(job.getJobTitle()),
                fLabel, fValue, leftX, rightX, y);
        y += rowStep;

        // Row 3: Printing Size (printing size only) | Printing Colour
        int midX = leftX + innerW / 2 + 10;
        String printSize = printing != null ? nvlBlank(printing.getSize()) : "";
        String printColor = printing != null ? nvlBlank(printing.getColor()) : "";
        drawFieldLine(g, hi ? "प्रिंटिंग साईज" : "Printing Size", printSize,
                fLabel, fValue, leftX, midX - 18, y);
        drawFieldLine(g, hi ? "प्रिंटिंग कलर" : "Printing Colour", printColor,
                fLabel, fValue, midX, rightX, y);
        y += rowStep;

        // Row 4: Printing Quantity (printing qty + printing unit) | Printing Type
        String printQty = "";
        if (printing != null && printing.getQty() > 0) {
            String u = cleanSelect(printing.getUnits());
            printQty = printing.getQty() + (u.isEmpty() ? "" : " " + u);
        }
        drawFieldLine(g, hi ? "प्रिंटिंग मात्रा" : "Printing Quantity", printQty,
                fLabel, fValue, leftX, midX - 18, y);
        drawFieldLine(g, hi ? "प्रिंटिंग" : "Printing Type", nvlBlank(card.getPrintingType()),
                fLabel, fValue, midX, rightX, y);
        y += rowStep;

        // Row 5: Printing Set | Set Colour
        drawFieldLine(g, hi ? "प्रिंटिंग सेट" : "Printing Set", nvlBlank(card.getPrintingSet()),
                fLabel, fValue, leftX, midX - 18, y);
        drawFieldLine(g, hi ? "सेट कलर" : "Set Colour", nvlBlank(card.getSetColour()),
                fLabel, fValue, midX, rightX, y);
        y += rowStep;

        // Row 6: P.S. PLATE | CTP (from card or CTP qty + backing) | VIPON (3 columns)
        int colW = innerW / 3;
        String ctpVal = !isBlank(card.getCtpPlates()) ? card.getCtpPlates().trim()
                : JobCardService.formatCtpValue(ctp);
        drawFieldLine(g, "P.S. PLATE", nvlBlank(card.getPsPlate()),
                fLabel, fValue, leftX, leftX + colW - 12, y);
        drawFieldLine(g, "CTP", ctpVal,
                fLabel, fValue, leftX + colW, leftX + 2 * colW - 12, y);
        drawFieldLine(g, "VIPON", nvlBlank(card.getVPon()),
                fLabel, fValue, leftX + 2 * colW, rightX, y);
        y += rowStep;

        // Row 7: Paper
        drawFieldLine(g, hi ? "पेपर" : "Paper", buildPaperLine(paper, card),
                fLabel, fValue, leftX, rightX, y);
        y += rowStep;

        // Row 8: Machine Size / Name & Instructions
        drawFieldLine(g, hi ? "मशीन साईज" : "Machine Size", buildMachineLine(card),
                fLabel, fValue, leftX, rightX, y);
        y += rowStep;

        // Row 9: Final Counter | Actual Printed / Wastage
        String fc = card.getFinalCounter() != null ? card.getFinalCounter().toString() : "";
        String actWas = "";
        if (card.getActualPrintedQty() != null || card.getWastageQty() != null) {
            actWas = (hi ? "प्रिंट: " : "Printed: ") + nvlInt(card.getActualPrintedQty())
                    + "  |  " + (hi ? "वेस्टेज: " : "Wastage: ") + nvlInt(card.getWastageQty());
        }
        drawFieldLine(g, "Final Counter", fc, fLabel, fValue, leftX, midX - 18, y);
        drawFieldLine(g, hi ? "प्रिंट / वेस्टेज" : "Printed / Wastage", actWas, fLabel, fValue, midX, rightX, y);
        y += rowStep;

        // Row 10: Instructions / Remarks
        String remarks = joinNonBlank(" | ", card.getPrintingInstructions(), card.getProductionRemarks());
        drawFieldLine(g, hi ? "निर्देश / रिमार्क्स" : "Remarks", remarks,
                fLabel, fValue, leftX, rightX, y);

        // ── 3. BINDING & FINISHING SECTION ────────────────────────────────────
        y += 42;
        drawCentered(g, hi ? "बॉन्डिंग" : "BINDING & FINISHING", fSection, C_BLACK, boxX + boxW / 2, y);
        y += 30;

        int finishStep = 34;
        String bindingDetails = buildBindingLine(bindings);
        String bindingStatus = formatWorkflowStatus(card.getBindingStatus(), hi);
        String bindingVal = joinNonBlank("  —  ", bindingDetails, bindingStatus);
        drawFieldLine(g, hi ? "बाइंडिंग" : "Binding",
                bindingVal, fLabel, fValue, leftX, rightX, y);
        y += finishStep;

        String lamDetails = buildLaminationLine(laminations);
        String lamStatus = formatWorkflowStatus(card.getFoldingStatus(), hi);
        String lamVal = joinNonBlank("  —  ", lamDetails, lamStatus);
        drawFieldLine(g, hi ? "लेमिनेशन" : "Lamination",
                lamVal, fLabel, fValue, leftX, rightX, y);
        y += finishStep;

        drawFieldLine(g, hi ? "परफेक्ट" : "Perfect Binding",
                formatWorkflowStatus(card.getPerfectBindingStatus(), hi), fLabel, fValue, leftX, rightX, y);
        y += finishStep;

        drawFieldLine(g, hi ? "पिन सिलाई" : "Pin Stitching",
                formatWorkflowStatus(card.getPinStitchingStatus(), hi), fLabel, fValue, leftX, rightX, y);
        y += finishStep;

        drawFieldLine(g, hi ? "कम्पलीट बुक" : "Complete Book",
                formatWorkflowStatus(card.getCompleteBookStatus(), hi), fLabel, fValue, leftX, rightX, y);

        // ── 4. SIGNATURE FOOTER (at bottom of box) ────────────────────────────
        int sigY = boxY + boxH - 26;
        int sigColW = innerW / 4;

        drawSignatureField(g, hi ? "हस्ताक्षर" : "Signature", nvlBlank(card.getOperatorName()),
                fLabel, fSmall, leftX, leftX + sigColW - 14, sigY);
        drawSignatureField(g, hi ? "तैयार कर्ता" : "Prepared By", nvlBlank(card.getPreparedBy()),
                fSmall, fSmall, leftX + sigColW, leftX + 2 * sigColW - 14, sigY);
        drawSignatureField(g, hi ? "जाँच कर्ता" : "Checked By", nvlBlank(card.getCheckedBy()),
                fSmall, fSmall, leftX + 2 * sigColW, leftX + 3 * sigColW - 14, sigY);
        drawSignatureField(g, hi ? "अधिकृत" : "Authorized By", nvlBlank(card.getAuthorizedBy()),
                fSmall, fSmall, leftX + 3 * sigColW, rightX, sigY);
    }

    // ── Vector Text & Line Primitives ─────────────────────────────────────────

    private void drawFieldLine(Graphics2D g, String label, String value,
                               Font fLabel, Font fValue, int x1, int x2, int y) {
        g.setFont(fLabel);
        g.setColor(C_BLACK);
        g.drawString(label, x1, y);

        int labelW = (int) Math.ceil(new TextLayout(label, fLabel, g.getFontRenderContext()).getAdvance());
        int lineStart = x1 + labelW + 8;
        if (lineStart < x2) {
            g.setColor(C_LINE);
            g.setStroke(new BasicStroke(0.75f));
            g.drawLine(lineStart, y + 3, x2, y + 3);
        }

        if (value != null && !value.isBlank() && lineStart + 6 < x2) {
            g.setFont(fValue);
            g.setColor(C_DARK);
            String clipped = clipText(g, fValue, value, x2 - lineStart - 8);
            g.drawString(clipped, lineStart + 6, y - 1);
        }
    }

    private void drawSignatureField(Graphics2D g, String label, String name,
                                    Font fLabel, Font fValue, int x1, int x2, int y) {
        g.setFont(fLabel);
        g.setColor(C_BLACK);
        g.drawString(label, x1, y);

        int labelW = (int) Math.ceil(new TextLayout(label, fLabel, g.getFontRenderContext()).getAdvance());
        int lineStart = x1 + labelW + 6;
        if (lineStart < x2) {
            g.setColor(C_LINE);
            g.setStroke(new BasicStroke(0.75f));
            g.drawLine(lineStart, y + 2, x2, y + 2);
            if (name != null && !name.isBlank()) {
                g.setFont(fValue);
                g.setColor(C_DARK);
                g.drawString(clipText(g, fValue, name, x2 - lineStart - 4), lineStart + 4, y - 1);
            }
        }
    }

    private void drawLeft(Graphics2D g, String text, Font font, Color c, int x, int y) {
        g.setFont(font);
        g.setColor(c);
        g.drawString(text, x, y);
    }

    private void drawRight(Graphics2D g, String text, Font font, Color c, int rightX, int y) {
        g.setFont(font);
        g.setColor(c);
        int w = (int) Math.ceil(new TextLayout(text, font, g.getFontRenderContext()).getAdvance());
        g.drawString(text, rightX - w, y);
    }

    private void drawCentered(Graphics2D g, String text, Font font, Color c, int centerX, int y) {
        g.setFont(font);
        g.setColor(c);
        int w = (int) Math.ceil(new TextLayout(text, font, g.getFontRenderContext()).getAdvance());
        g.drawString(text, centerX - w / 2, y);
    }

    private static String clipText(Graphics2D g, Font f, String text, int maxW) {
        if (maxW <= 10 || text == null || text.isEmpty()) return "";
        FontMetrics fm = g.getFontMetrics(f);
        if (fm.stringWidth(text) <= maxW) return text;
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() > 1 && fm.stringWidth(sb + "...") > maxW) {
            sb.deleteCharAt(sb.length() - 1);
        }
        return sb + "...";
    }

    private static String resolveFontFamily() {
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String pref : List.of("Nirmala UI", "Mangal", "Noto Sans Devanagari", "Arial Unicode MS")) {
            for (String f : available) {
                if (f.equalsIgnoreCase(pref)) return f;
            }
        }
        return Font.SANS_SERIF;
    }

    // ── Value Builders ────────────────────────────────────────────────────────

    private static String buildPaperLine(Paper paper, JobCard card) {
        StringBuilder sb = new StringBuilder();
        if (paper != null) {
            if (paper.getQty() > 0) sb.append(paper.getQty()).append(" ");
            String pUnit = cleanSelect(paper.getUnits());
            if (!pUnit.isEmpty()) sb.append(pUnit).append(" ");
            String pSize = cleanSelect(paper.getSize());
            if (!pSize.isEmpty()) sb.append(pSize).append(" ");
            String pGsm = cleanSelect(paper.getGsm());
            if (!pGsm.isEmpty()) sb.append(pGsm).append(" GSM ");
            String pType = cleanSelect(paper.getType());
            if (!pType.isEmpty()) sb.append(pType).append(" ");
        }
        if (!isBlank(card.getPaperInstructions())) sb.append("| ").append(card.getPaperInstructions());
        return sb.toString().trim();
    }

    private static String cleanSelect(String v) {
        if (isBlank(v)) return "";
        String t = v.trim();
        return t.toLowerCase().startsWith("select ") ? "" : t;
    }

    private static String buildBindingLine(java.util.List<Binding> bindings) {
        if (bindings == null || bindings.isEmpty()) return "";
        StringBuilder all = new StringBuilder();
        for (Binding b : bindings) {
            StringBuilder one = new StringBuilder();
            if (b.getQty() > 0) one.append(b.getQty()).append(" ");
            String u = cleanSelect(b.getUnits());
            if (!u.isEmpty()) one.append(u).append(" ");
            String proc = cleanSelect(b.getProcess());
            if (!proc.isEmpty()) one.append(proc);
            String s = one.toString().trim();
            if (!s.isEmpty()) {
                if (all.length() > 0) all.append(" | ");
                all.append(s);
            }
        }
        return all.toString();
    }

    private static String buildLaminationLine(java.util.List<Lamination> laminations) {
        if (laminations == null || laminations.isEmpty()) return "";
        StringBuilder all = new StringBuilder();
        for (Lamination l : laminations) {
            StringBuilder one = new StringBuilder();
            if (l.getQty() > 0) one.append(l.getQty()).append(" ");
            String u = cleanSelect(l.getUnit());
            if (!u.isEmpty()) one.append(u).append(" ");
            String sz = cleanSelect(l.getSize());
            if (!sz.isEmpty()) one.append(sz).append(" ");
            String tp = cleanSelect(l.getType());
            if (!tp.isEmpty()) one.append(tp).append(" ");
            String sd = cleanSelect(l.getSide());
            if (!sd.isEmpty() && !"N/A".equalsIgnoreCase(sd)) one.append(sd);
            String s = one.toString().trim();
            if (!s.isEmpty()) {
                if (all.length() > 0) all.append(" | ");
                all.append(s);
            }
        }
        return all.toString();
    }

    private static String buildMachineLine(JobCard card) {
        StringBuilder sb = new StringBuilder();
        if (!isBlank(card.getMachineName())) sb.append(card.getMachineName()).append(" ");
        if (!isBlank(card.getMachineSize())) sb.append(card.getMachineSize()).append("  ");
        if (!isBlank(card.getMachineInstructions())) sb.append(card.getMachineInstructions()).append("  ");
        if (!isBlank(card.getCuttingInstructions())) sb.append("Cut: ").append(card.getCuttingInstructions()).append("  ");
        if (!isBlank(card.getOtherInstructions()))   sb.append(card.getOtherInstructions());
        return sb.toString().trim();
    }

    private static String formatWorkflowStatus(String status, boolean hi) {
        String s = status != null ? status.toUpperCase() : "PENDING";
        return switch (s) {
            case "COMPLETED"   -> hi ? "पूर्ण (Completed)" : "Completed";
            case "IN_PROGRESS" -> hi ? "चालू (In Progress)" : "In Progress";
            default            -> ""; // Leave blank for clean physical-card fill-in when pending
        };
    }

    private static String joinNonBlank(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!isBlank(p)) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private static boolean isBlank(String v)  { return v == null || v.isBlank(); }
    private static String nvlBlank(String v)  { return isBlank(v) ? "" : v.trim(); }
    private static String nvl(String v)       { return isBlank(v) ? "-" : v.trim(); }
    private static String nvlInt(Integer v)   { return v == null ? "-" : v.toString(); }
}

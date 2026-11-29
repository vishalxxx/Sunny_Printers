package controller;

import java.awt.Desktop;
import java.io.File;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import model.Binding;
import model.Job;
import model.JobCard;
import model.JobItem;
import model.Lamination;
import model.Paper;
import model.Printing;
import repository.BindingItemRepository;
import repository.LaminationItemRepository;
import repository.PaperItemRepository;
import repository.PrintingItemRepository;
import service.JobCardPdfService;
import service.JobCardService;
import service.JobItemService;
import utils.Toast;

/**
 * Controller for the Job Card editor screen (job_card.fxml) with Hindi / English translation toggle.
 */
public class JobCardController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    // ── Toolbar & Language ────────────────────────────────────────────────────
    @FXML private VBox         rootVBox;
    @FXML private Label        cardNumberLabel;
    @FXML private Label        jobTitleLabel;
    @FXML private ToggleButton langToggleBtn;
    @FXML private Button       backBtn;
    @FXML private Button       saveBtn;
    @FXML private Button       printBtn;
    @FXML private Button       pdfBtn;
    @FXML private Button       reprintBtn;

    // ── Section Titles & Field Labels (for Hindi/English toggle) ──────────────
    @FXML private Label secClientTitle;
    @FXML private Label lblClientName;
    @FXML private Label lblJobNumber;
    @FXML private Label lblJobName;
    @FXML private Label lblJobDate;
    @FXML private Label lblDeliveryDate;

    @FXML private Label secPrintingTitle;
    @FXML private Label lblPrintSize;
    @FXML private Label lblPrintColour;
    @FXML private Label lblSheetQty;
    @FXML private Label lblPrintingType;
    @FXML private Label lblPrintingSet;
    @FXML private Label lblSetColour;
    @FXML private Label lblPsPlate;
    @FXML private Label lblCtpPlates;
    @FXML private Label lblVPon;
    @FXML private Label lblPrintInst;

    @FXML private Label secPaperTitle;
    @FXML private Label lblPaperQty;
    @FXML private Label lblPaperSize;
    @FXML private Label lblPaperGsm;
    @FXML private Label lblPaperType;
    @FXML private Label lblPaperSpec;
    @FXML private Label lblPaperInst;

    @FXML private Label secMachineTitle;
    @FXML private Label lblMachineName;
    @FXML private Label lblMachineSize;
    @FXML private Label lblMachineInst;
    @FXML private Label lblCuttingInst;
    @FXML private Label lblOtherInst;

    @FXML private Label secWorkflowTitle;
    @FXML private Label lblBinding;
    @FXML private Label lblFolding;
    @FXML private Label lblPerfectBinding;
    @FXML private Label lblPinStitching;
    @FXML private Label lblCompleteBook;
    @FXML private Label lblBindingDetails;
    @FXML private Label bindingDetailsField;
    @FXML private Label lblLaminationDetails;
    @FXML private Label laminationDetailsField;

    @FXML private Label secTrackingTitle;
    @FXML private Label lblFinalCounter;
    @FXML private Label lblActualPrinted;
    @FXML private Label lblWastageQty;
    @FXML private Label lblOperatorName;
    @FXML private Label lblRemarks;

    @FXML private Label secAuthTitle;
    @FXML private Label lblPreparedBy;
    @FXML private Label lblCheckedBy;
    @FXML private Label lblAuthorizedBy;

    // ── Data Controls ─────────────────────────────────────────────────────────
    @FXML private Label   clientNameField;
    @FXML private Label   jobNumberField;
    @FXML private Label   jobNameField;
    @FXML private Label   jobDateField;
    @FXML private Label   deliveryDateField;

    @FXML private Label   printSizeField;
    @FXML private Label   printColourField;
    @FXML private Label   sheetQtyField;

    @FXML private TextField  printingTypeField;
    @FXML private TextField  printingSetField;
    @FXML private TextField  setColourField;
    @FXML private TextField  psPlateField;
    @FXML private TextField  ctpPlatesField;
    @FXML private TextField  vPonField;
    @FXML private TextArea   printingInstructionsArea;

    @FXML private Label   paperQtyField;
    @FXML private Label   paperSizeField;
    @FXML private Label   paperGsmField;
    @FXML private Label   paperTypeField;

    @FXML private TextField  paperSpecField;
    @FXML private TextArea   paperInstructionsArea;

    @FXML private TextField  machineNameField;
    @FXML private TextField  machineSizeField;
    @FXML private TextArea   machineInstructionsArea;
    @FXML private TextArea   cuttingInstructionsArea;
    @FXML private TextArea   otherInstructionsArea;

    @FXML private ComboBox<String> bindingStatusCombo;
    @FXML private ComboBox<String> foldingStatusCombo;
    @FXML private ComboBox<String> perfectBindingStatusCombo;
    @FXML private ComboBox<String> pinStitchingStatusCombo;
    @FXML private ComboBox<String> completeBookStatusCombo;

    @FXML private TextField  finalCounterField;
    @FXML private TextField  actualPrintedQtyField;
    @FXML private TextField  wastageQtyField;
    @FXML private TextField  operatorNameField;
    @FXML private TextArea   productionRemarksArea;

    @FXML private TextField  preparedByField;
    @FXML private TextField  checkedByField;
    @FXML private TextField  authorizedByField;

    // ── State ─────────────────────────────────────────────────────────────────

    private boolean isHindi = true; // Default to Hindi matching physical Job Card
    private Job                currentJob;
    private JobCard            currentCard;
    private List<JobItem>      currentItems;
    private String             clientName;

    private final JobCardService    cardService = new JobCardService();
    private final JobItemService    itemService = new JobItemService();
    private final JobCardPdfService pdfService  = new JobCardPdfService();

    // ── Initialization ────────────────────────────────────────────────────────

    @FXML
    private void initialize() {
        List<ComboBox<String>> combos = List.of(
                bindingStatusCombo, foldingStatusCombo, perfectBindingStatusCombo,
                pinStitchingStatusCombo, completeBookStatusCombo);
        for (ComboBox<String> cb : combos) {
            cb.setItems(FXCollections.observableArrayList("PENDING", "IN_PROGRESS", "COMPLETED"));
            cb.setButtonCell(statusListCell());
            cb.setCellFactory(lv -> statusListCell());
            cb.getSelectionModel().selectFirst();
        }
        if (langToggleBtn != null) {
            langToggleBtn.setSelected(true);
            isHindi = true;
        }
        applyLanguage();
    }

    @FXML
    private void handleLanguageToggle() {
        isHindi = langToggleBtn != null && langToggleBtn.isSelected();
        applyLanguage();
    }

    private void applyLanguage() {
        if (langToggleBtn != null) {
            langToggleBtn.setText(isHindi ? "भाषा: हिन्दी (Switch to English)" : "Language: English (हिन्दी में बदलें)");
        }

        if (isHindi) {
            if (backBtn != null)    backBtn.setText("← वापस");
            if (saveBtn != null)    saveBtn.setText("💾 सेव करें");
            if (printBtn != null)   printBtn.setText("🖨️ प्रिंट");
            if (pdfBtn != null)     pdfBtn.setText("📄 PDF डाउनलोड");
            if (reprintBtn != null) reprintBtn.setText("🔁 री-प्रिंट");

            setText(secClientTitle,   "ग्राहक और जॉब विवरण (CLIENT & JOB INFORMATION)");
            setText(lblClientName,    "क्लाइंट नाम :");
            setText(lblJobNumber,     "जॉब नंबर :");
            setText(lblJobName,       "जॉब का नाम :");
            setText(lblJobDate,       "दिनांक :");
            setText(lblDeliveryDate,  "डिलीवरी दिनांक :");

            setText(secPrintingTitle, "प्रिंटिंग विवरण (PRINTING SPECIFICATIONS)");
            setText(lblPrintSize,     "प्रिंटिंग साईज :");
            setText(lblPrintColour,   "प्रिंटिंग कलर :");
            setText(lblSheetQty,      "प्रिंटिंग मात्रा :");
            setText(lblPrintingType,  "प्रिंटिंग :");
            setText(lblPrintingSet,   "प्रिंटिंग सेट :");
            setText(lblSetColour,     "सेट कलर :");
            setText(lblPsPlate,       "P.S. PLATE :");
            setText(lblCtpPlates,     "CTP :");
            setText(lblVPon,          "VIPON :");
            setText(lblPrintInst,     "अतिरिक्त निर्देश :");

            setText(secPaperTitle,    "पेपर विवरण (PAPER DETAILS)");
            setText(lblPaperQty,      "पेपर मात्रा :");
            setText(lblPaperSize,     "पेपर साईज :");
            setText(lblPaperGsm,      "पेपर GSM :");
            setText(lblPaperType,     "पेपर प्रकार :");
            setText(lblPaperSpec,     "पेपर विवरण :");
            setText(lblPaperInst,     "पेपर निर्देश :");

            setText(secMachineTitle,  "मशीन विवरण (MACHINE DETAILS)");
            setText(lblMachineName,   "मशीन नाम :");
            setText(lblMachineSize,   "मशीन साईज :");
            setText(lblMachineInst,   "मशीन निर्देश :");
            setText(lblCuttingInst,   "कटिंग निर्देश :");
            setText(lblOtherInst,     "अन्य निर्देश :");

            setText(secWorkflowTitle, "बॉन्डिंग / फिनिशिंग (BINDING & FINISHING)");
            setText(lblBinding,       "बाइंडिंग :");
            setText(lblFolding,       "लेमिनेशन :");
            setText(lblPerfectBinding,"परफेक्ट :");
            setText(lblPinStitching,  "पिन सिलाई :");
            setText(lblCompleteBook,  "कम्पलीट बुक :");
            setText(lblBindingDetails,"बाइंडिंग विवरण :");
            setText(lblLaminationDetails,"लेमिनेशन विवरण :");

            setText(secTrackingTitle, "प्रोडक्शन ट्रैकिंग (PRODUCTION TRACKING)");
            setText(lblFinalCounter,  "Final Counter :");
            setText(lblActualPrinted, "वास्तविक प्रिंट :");
            setText(lblWastageQty,    "वेस्टेज मात्रा :");
            setText(lblOperatorName,  "ऑपरेटर नाम :");
            setText(lblRemarks,       "रिमार्क्स :");

            setText(secAuthTitle,     "हस्ताक्षर और स्वीकृति (AUTHORIZATION)");
            setText(lblPreparedBy,    "तैयार कर्ता :");
            setText(lblCheckedBy,     "जाँच कर्ता :");
            setText(lblAuthorizedBy,  "अधिकृत :");
        } else {
            if (backBtn != null)    backBtn.setText("← Back");
            if (saveBtn != null)    saveBtn.setText("💾 Save");
            if (printBtn != null)   printBtn.setText("🖨️ Print");
            if (pdfBtn != null)     pdfBtn.setText("📄 Download PDF");
            if (reprintBtn != null) reprintBtn.setText("🔁 Reprint");

            setText(secClientTitle,   "CLIENT & JOB INFORMATION");
            setText(lblClientName,    "Client Name:");
            setText(lblJobNumber,     "Job Number:");
            setText(lblJobName,       "Job Name / Title:");
            setText(lblJobDate,       "Job Date:");
            setText(lblDeliveryDate,  "Delivery Date:");

            setText(secPrintingTitle, "PRINTING SPECIFICATIONS");
            setText(lblPrintSize,     "Printing Size:");
            setText(lblPrintColour,   "Printing Colour:");
            setText(lblSheetQty,      "Printing Quantity:");
            setText(lblPrintingType,  "Printing Type:");
            setText(lblPrintingSet,   "Printing Set:");
            setText(lblSetColour,     "Set Colour:");
            setText(lblPsPlate,       "P.S. Plate:");
            setText(lblCtpPlates,     "CTP Plates:");
            setText(lblVPon,          "V-Pon:");
            setText(lblPrintInst,     "Additional Instructions:");

            setText(secPaperTitle,    "PAPER DETAILS");
            setText(lblPaperQty,      "Paper Quantity:");
            setText(lblPaperSize,     "Paper Size:");
            setText(lblPaperGsm,      "Paper GSM:");
            setText(lblPaperType,     "Paper Type:");
            setText(lblPaperSpec,     "Paper Specifications:");
            setText(lblPaperInst,     "Additional Instructions:");

            setText(secMachineTitle,  "MACHINE DETAILS");
            setText(lblMachineName,   "Machine Name:");
            setText(lblMachineSize,   "Machine Size:");
            setText(lblMachineInst,   "Machine Instructions:");
            setText(lblCuttingInst,   "Cutting Instructions:");
            setText(lblOtherInst,     "Other Instructions:");

            setText(secWorkflowTitle, "PRODUCTION / FINISHING WORKFLOW");
            setText(lblBinding,       "Binding:");
            setText(lblFolding,       "Lamination:");
            setText(lblPerfectBinding,"Perfect Binding:");
            setText(lblPinStitching,  "Pin Stitching:");
            setText(lblCompleteBook,  "Complete Book:");
            setText(lblBindingDetails,"Binding Details:");
            setText(lblLaminationDetails,"Lamination Details:");

            setText(secTrackingTitle, "PRODUCTION TRACKING");
            setText(lblFinalCounter,  "Final Counter:");
            setText(lblActualPrinted, "Actual Printed Qty:");
            setText(lblWastageQty,    "Wastage Quantity:");
            setText(lblOperatorName,  "Operator Name:");
            setText(lblRemarks,       "Remarks:");

            setText(secAuthTitle,     "AUTHORIZATION");
            setText(lblPreparedBy,    "Prepared By:");
            setText(lblCheckedBy,     "Checked By:");
            setText(lblAuthorizedBy,  "Authorized By:");
        }

        // Refresh combo display cells for current language
        refreshComboCells();
    }

    private void refreshComboCells() {
        List<ComboBox<String>> combos = List.of(
                bindingStatusCombo, foldingStatusCombo, perfectBindingStatusCombo,
                pinStitchingStatusCombo, completeBookStatusCombo);
        for (ComboBox<String> cb : combos) {
            if (cb == null) continue;
            String val = cb.getValue();
            cb.setButtonCell(statusListCell());
            cb.setCellFactory(lv -> statusListCell());
            cb.setValue(val);
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public void openForJob(Job job, String clientName) {
        this.currentJob   = job;
        this.clientName   = clientName;
        this.currentItems = itemService.getJobItems(job.getUuid());

        new Thread(() -> {
            JobCard card = cardService.generateOrGet(job, currentItems);
            Platform.runLater(() -> {
                this.currentCard = card;
                populateScreen();
            });
        }, "job-card-loader").start();
    }

    // ── Screen Population ─────────────────────────────────────────────────────

    private void populateScreen() {
        if (currentCard == null || currentJob == null) return;

        cardNumberLabel.setText("JOB CARD  –  " + currentCard.getJobCardNumber());
        jobTitleLabel.setText(nvl(currentJob.getJobTitle()));

        clientNameField.setText(nvl(clientName));
        jobNumberField.setText(nvl(currentJob.getJobNo()));
        jobNameField.setText(nvl(currentJob.getJobTitle()));
        jobDateField.setText(currentJob.getJobDate() != null ? DATE_FMT.format(currentJob.getJobDate()) : "-");
        deliveryDateField.setText(currentJob.getDeliveryDate() != null ? DATE_FMT.format(currentJob.getDeliveryDate()) : "-");

        PrintingItemRepository pir = new PrintingItemRepository();
        for (JobItem ji : currentItems) {
            if ("Printing".equalsIgnoreCase(ji.getType())) {
                Printing p = pir.findByJobItemUuid(ji.getUuid());
                if (p != null) {
                    printSizeField.setText(nvl(p.getSize()));
                    printColourField.setText(nvl(p.getColor()));
                    String unit = (p.getUnits() != null && !"Select Unit".equalsIgnoreCase(p.getUnits())) ? p.getUnits().trim() : "";
                    String qtyText = p.getQty() > 0 ? (p.getQty() + (unit.isEmpty() ? "" : " " + unit)) : "-";
                    sheetQtyField.setText(qtyText);
                    break;
                }
            }
        }

        PaperItemRepository paperRepo = new PaperItemRepository();
        Paper firstPaper = null;
        for (JobItem ji : currentItems) {
            if ("Paper".equalsIgnoreCase(ji.getType())) {
                Paper p = paperRepo.findByJobItemUuid(ji.getUuid());
                if (p != null) {
                    firstPaper = p;
                    String pUnit = (p.getUnits() != null && !"Select Unit".equalsIgnoreCase(p.getUnits())) ? p.getUnits().trim() : "";
                    String qtyDisplay = p.getQty() > 0
                            ? (p.getQty() + (pUnit.isEmpty() ? "" : " " + pUnit))
                            : (pUnit.isEmpty() ? "-" : pUnit);
                    paperQtyField.setText(qtyDisplay);
                    paperSizeField.setText(cleanSelect(p.getSize()));
                    paperGsmField.setText(cleanSelect(p.getGsm()));
                    paperTypeField.setText(cleanSelect(p.getType()));
                    break;
                }
            }
        }

        if (bindingDetailsField != null) {
            BindingItemRepository bindingRepo = new BindingItemRepository();
            StringBuilder bSpec = new StringBuilder();
            for (JobItem ji : currentItems) {
                if ("Binding".equalsIgnoreCase(ji.getType())) {
                    Binding b = bindingRepo.findByJobItemUuid(ji.getUuid());
                    if (b != null) {
                        StringBuilder one = new StringBuilder();
                        if (b.getQty() > 0) one.append(b.getQty()).append(" ");
                        String u = cleanSelect(b.getUnits());
                        if (!"-".equals(u)) one.append(u).append(" ");
                        String proc = cleanSelect(b.getProcess());
                        if (!"-".equals(proc) && !"Select Binding".equalsIgnoreCase(proc)) one.append(proc);
                        String s = one.toString().trim();
                        if (!s.isEmpty()) {
                            if (bSpec.length() > 0) bSpec.append(" | ");
                            bSpec.append(s);
                        }
                    }
                }
            }
            bindingDetailsField.setText(bSpec.length() > 0 ? bSpec.toString() : "-");
        }

        if (laminationDetailsField != null) {
            LaminationItemRepository lamRepo = new LaminationItemRepository();
            StringBuilder lSpec = new StringBuilder();
            for (JobItem ji : currentItems) {
                if ("Lamination".equalsIgnoreCase(ji.getType())) {
                    Lamination l = lamRepo.findByJobItemUuid(ji.getUuid());
                    if (l != null) {
                        StringBuilder one = new StringBuilder();
                        if (l.getQty() > 0) one.append(l.getQty()).append(" ");
                        String u = cleanSelect(l.getUnit());
                        if (!"-".equals(u)) one.append(u).append(" ");
                        String sz = cleanSelect(l.getSize());
                        if (!"-".equals(sz)) one.append(sz).append(" ");
                        String tp = cleanSelect(l.getType());
                        if (!"-".equals(tp)) one.append(tp).append(" ");
                        String sd = cleanSelect(l.getSide());
                        if (!"-".equals(sd) && !"N/A".equalsIgnoreCase(sd)) one.append(sd);
                        String s = one.toString().trim();
                        if (!s.isEmpty()) {
                            if (lSpec.length() > 0) lSpec.append(" | ");
                            lSpec.append(s);
                        }
                    }
                }
            }
            laminationDetailsField.setText(lSpec.length() > 0 ? lSpec.toString() : "-");
        }

        setTextField(printingTypeField,          currentCard.getPrintingType());
        setTextField(printingSetField,           currentCard.getPrintingSet());
        setTextField(setColourField,             currentCard.getSetColour());
        setTextField(psPlateField,               currentCard.getPsPlate());
        setTextField(ctpPlatesField,             currentCard.getCtpPlates());
        setTextField(vPonField,                  currentCard.getVPon());
        setTextArea (printingInstructionsArea,   currentCard.getPrintingInstructions());

        String paperSpec = firstPaper != null ? JobCardService.buildPaperSpec(firstPaper) : currentCard.getPaperSpecifications();
        if (paperSpec == null || paperSpec.isBlank()) paperSpec = currentCard.getPaperSpecifications();
        setTextField(paperSpecField,             paperSpec);
        setTextArea (paperInstructionsArea,      currentCard.getPaperInstructions());

        setTextField(machineNameField,           currentCard.getMachineName());
        setTextField(machineSizeField,           currentCard.getMachineSize());
        setTextArea (machineInstructionsArea,    currentCard.getMachineInstructions());
        setTextArea (cuttingInstructionsArea,    currentCard.getCuttingInstructions());
        setTextArea (otherInstructionsArea,      currentCard.getOtherInstructions());

        selectCombo(bindingStatusCombo,          currentCard.getBindingStatus());
        selectCombo(foldingStatusCombo,          currentCard.getFoldingStatus());
        selectCombo(perfectBindingStatusCombo,   currentCard.getPerfectBindingStatus());
        selectCombo(pinStitchingStatusCombo,     currentCard.getPinStitchingStatus());
        selectCombo(completeBookStatusCombo,     currentCard.getCompleteBookStatus());

        setTextField(finalCounterField,          currentCard.getFinalCounter()     != null ? currentCard.getFinalCounter().toString() : "");
        setTextField(actualPrintedQtyField,      currentCard.getActualPrintedQty() != null ? currentCard.getActualPrintedQty().toString() : "");
        setTextField(wastageQtyField,            currentCard.getWastageQty()       != null ? currentCard.getWastageQty().toString() : "");
        setTextField(operatorNameField,          currentCard.getOperatorName());
        setTextArea (productionRemarksArea,      currentCard.getProductionRemarks());

        setTextField(preparedByField,            currentCard.getPreparedBy());
        setTextField(checkedByField,             currentCard.getCheckedBy());
        setTextField(authorizedByField,          currentCard.getAuthorizedBy());
    }

    // ── Action Handlers ───────────────────────────────────────────────────────

    @FXML
    private void handleSave() {
        collectFields();
        boolean ok = cardService.save(currentCard);
        if (ok) {
            toast(isHindi ? "जॉब कार्ड सेव हो गया ✓" : "Job Card saved successfully ✓");
        } else {
            toast("❌ Failed to save Job Card");
        }
    }

    @FXML
    private void handleDownloadPdf() {
        if (!ensureCardReady()) return;
        collectFields();
        cardService.save(currentCard);
        try {
            File pdf = pdfService.generate(currentJob, currentCard, currentItems, clientName, resolveLogoPath(), isHindi);
            if (pdf != null && pdf.exists()) {
                toast("PDF saved: " + pdf.getName() + " ✓");
                if (Desktop.isDesktopSupported()) {
                    new Thread(() -> {
                        try { Desktop.getDesktop().open(pdf); } catch (Exception ignored) {}
                    }).start();
                }
            }
        } catch (Exception e) {
            toast("❌ PDF generation failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    private void handlePrint() {
        if (!ensureCardReady()) return;
        collectFields();
        cardService.save(currentCard);
        try {
            File pdf = pdfService.generate(currentJob, currentCard, currentItems, clientName, resolveLogoPath(), isHindi);
            if (pdf != null && pdf.exists() && Desktop.isDesktopSupported()) {
                new Thread(() -> {
                    try { Desktop.getDesktop().print(pdf); } catch (Exception e) {
                        Platform.runLater(() -> toast("❌ Print failed: " + e.getMessage()));
                    }
                }).start();
                toast("Sending to printer... 🖨️");
            }
        } catch (Exception e) {
            toast("❌ Print failed: " + e.getMessage());
        }
    }

    @FXML
    private void handleReprint() {
        handlePrint();
    }

    @FXML
    private void handleBack() {
        MainController.getInstance().handleBack(null);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void collectFields() {
        if (currentCard == null) return;

        currentCard.setPrintingType(tf(printingTypeField));
        currentCard.setPrintingSet(tf(printingSetField));
        currentCard.setSetColour(tf(setColourField));
        currentCard.setPsPlate(tf(psPlateField));
        currentCard.setCtpPlates(tf(ctpPlatesField));
        currentCard.setVPon(tf(vPonField));
        currentCard.setPrintingInstructions(ta(printingInstructionsArea));

        currentCard.setPaperSpecifications(tf(paperSpecField));
        currentCard.setPaperInstructions(ta(paperInstructionsArea));

        currentCard.setMachineName(tf(machineNameField));
        currentCard.setMachineSize(tf(machineSizeField));
        currentCard.setMachineInstructions(ta(machineInstructionsArea));
        currentCard.setCuttingInstructions(ta(cuttingInstructionsArea));
        currentCard.setOtherInstructions(ta(otherInstructionsArea));

        currentCard.setBindingStatus(cv(bindingStatusCombo));
        currentCard.setFoldingStatus(cv(foldingStatusCombo));
        currentCard.setPerfectBindingStatus(cv(perfectBindingStatusCombo));
        currentCard.setPinStitchingStatus(cv(pinStitchingStatusCombo));
        currentCard.setCompleteBookStatus(cv(completeBookStatusCombo));

        currentCard.setFinalCounter(parseNullableInt(tf(finalCounterField)));
        currentCard.setActualPrintedQty(parseNullableInt(tf(actualPrintedQtyField)));
        currentCard.setWastageQty(parseNullableInt(tf(wastageQtyField)));
        currentCard.setOperatorName(tf(operatorNameField));
        currentCard.setProductionRemarks(ta(productionRemarksArea));

        currentCard.setPreparedBy(tf(preparedByField));
        currentCard.setCheckedBy(tf(checkedByField));
        currentCard.setAuthorizedBy(tf(authorizedByField));
    }

    private boolean ensureCardReady() {
        if (currentCard == null || currentJob == null) {
            toast("❌ Job Card not loaded yet.");
            return false;
        }
        return true;
    }

    private String resolveLogoPath() {
        File f = new File(System.getProperty("user.home"), ".sunnyprinters/logo.png");
        if (f.exists()) return f.getAbsolutePath();
        f = new File(System.getProperty("user.home"), ".sunnyprinters/logo.jpg");
        if (f.exists()) return f.getAbsolutePath();
        return null;
    }

    private void toast(String msg) {
        try {
            Stage stage = (Stage) rootVBox.getScene().getWindow();
            Toast.show(stage, msg);
        } catch (Exception ignored) {
            System.out.println("[JobCard] " + msg);
        }
    }

    private static void setText(Label lbl, String text) { if (lbl != null) lbl.setText(text); }
    private static void setTextField(TextField tf, String val) { if (tf != null) tf.setText(val != null ? val : ""); }
    private static void setTextArea(TextArea ta, String val) { if (ta != null) ta.setText(val != null ? val : ""); }
    private static void selectCombo(ComboBox<String> cb, String val) {
        if (cb == null) return;
        cb.getSelectionModel().select(val != null ? val : "PENDING");
        if (cb.getSelectionModel().getSelectedItem() == null) cb.getSelectionModel().selectFirst();
    }
    private static String tf(TextField f) { return f != null ? f.getText() : ""; }
    private static String ta(TextArea  a) { return a != null ? a.getText() : ""; }
    private static String cv(ComboBox<String> c) {
        return c != null && c.getValue() != null ? c.getValue() : "PENDING";
    }
    private static Integer parseNullableInt(String s) {
        try { return (s == null || s.isBlank()) ? null : Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return null; }
    }
    private static String nvl(String v) { return (v == null || v.isBlank()) ? "-" : v; }
    private static String cleanSelect(String v) {
        return (v == null || v.isBlank() || v.trim().toLowerCase().startsWith("select ")) ? "-" : v.trim();
    }

    private ListCell<String> statusListCell() {
        final boolean hi = this.isHindi;
        return new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); return; }
                switch (item) {
                    case "PENDING"     -> setText(hi ? "⬜ बाकी (Pending)" : "⬜ Pending");
                    case "IN_PROGRESS" -> setText(hi ? "▶ चालू (In Progress)" : "▶ In Progress");
                    case "COMPLETED"   -> setText(hi ? "✅ पूर्ण (Completed)" : "✅ Completed");
                    default            -> setText(item);
                }
            }
        };
    }
}

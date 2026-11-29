package model;

import java.time.LocalDate;

/**
 * Represents a Job Card associated with a Job.
 * Stores only production-specific information not already present in jobs / job_items tables.
 */
public class JobCard {

    // ── Identity ──────────────────────────────────────────────────────────────
    private String uuid;
    private String jobCardNumber;   // Auto-generated display number, e.g. JC-2024-0001
    private String jobUuid;         // FK → jobs.uuid

    // ── Dates ─────────────────────────────────────────────────────────────────
    private LocalDate cardDate;

    // ── Printing Specifications (supplement to printing_items) ───────────────
    private String printingType;        // e.g. S/S, D/S
    private String printingSet;
    private String setColour;
    private String psPlate;
    private String ctpPlates;
    private String vPon;
    private String printingInstructions;

    // ── Paper Details (supplement to paper_items) ────────────────────────────
    private String paperSpecifications;
    private String paperInstructions;

    // ── Machine Details ───────────────────────────────────────────────────────
    private String machineName;
    private String machineSize;
    private String machineInstructions;
    private String cuttingInstructions;
    private String otherInstructions;

    // ── Production / Finishing Workflow ───────────────────────────────────────
    // Status values: PENDING | IN_PROGRESS | COMPLETED
    private String bindingStatus      = "PENDING";
    private String foldingStatus      = "PENDING";
    private String perfectBindingStatus = "PENDING";
    private String pinStitchingStatus = "PENDING";
    private String completeBookStatus = "PENDING";

    // ── Production Tracking ───────────────────────────────────────────────────
    private Integer finalCounter;
    private Integer actualPrintedQty;
    private Integer wastageQty;
    private String  productionRemarks;
    private String  operatorName;
    private String  operatorSignature;

    // ── Authorization ─────────────────────────────────────────────────────────
    private String preparedBy;
    private String checkedBy;
    private String authorizedBy;

    // ── Sync / Audit ─────────────────────────────────────────────────────────
    private String syncStatus   = "PENDING";
    private int    syncVersion  = 1;
    private int    isDeleted    = 0;
    private int    isActive     = 1;
    private String createdAt;
    private String updatedAt;

    public JobCard() {}

    // ── Getters / Setters ────────────────────────────────────────────────────

    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid; }

    public String getJobCardNumber() { return jobCardNumber; }
    public void setJobCardNumber(String jobCardNumber) { this.jobCardNumber = jobCardNumber; }

    public String getJobUuid() { return jobUuid; }
    public void setJobUuid(String jobUuid) { this.jobUuid = jobUuid; }

    public LocalDate getCardDate() { return cardDate; }
    public void setCardDate(LocalDate cardDate) { this.cardDate = cardDate; }

    public String getPrintingType() { return printingType; }
    public void setPrintingType(String printingType) { this.printingType = printingType; }

    public String getPrintingSet() { return printingSet; }
    public void setPrintingSet(String printingSet) { this.printingSet = printingSet; }

    public String getSetColour() { return setColour; }
    public void setSetColour(String setColour) { this.setColour = setColour; }

    public String getPsPlate() { return psPlate; }
    public void setPsPlate(String psPlate) { this.psPlate = psPlate; }

    public String getCtpPlates() { return ctpPlates; }
    public void setCtpPlates(String ctpPlates) { this.ctpPlates = ctpPlates; }

    public String getVPon() { return vPon; }
    public void setVPon(String vPon) { this.vPon = vPon; }

    public String getPrintingInstructions() { return printingInstructions; }
    public void setPrintingInstructions(String printingInstructions) { this.printingInstructions = printingInstructions; }

    public String getPaperSpecifications() { return paperSpecifications; }
    public void setPaperSpecifications(String paperSpecifications) { this.paperSpecifications = paperSpecifications; }

    public String getPaperInstructions() { return paperInstructions; }
    public void setPaperInstructions(String paperInstructions) { this.paperInstructions = paperInstructions; }

    public String getMachineName() { return machineName; }
    public void setMachineName(String machineName) { this.machineName = machineName; }

    public String getMachineSize() { return machineSize; }
    public void setMachineSize(String machineSize) { this.machineSize = machineSize; }

    public String getMachineInstructions() { return machineInstructions; }
    public void setMachineInstructions(String machineInstructions) { this.machineInstructions = machineInstructions; }

    public String getCuttingInstructions() { return cuttingInstructions; }
    public void setCuttingInstructions(String cuttingInstructions) { this.cuttingInstructions = cuttingInstructions; }

    public String getOtherInstructions() { return otherInstructions; }
    public void setOtherInstructions(String otherInstructions) { this.otherInstructions = otherInstructions; }

    public String getBindingStatus() { return bindingStatus; }
    public void setBindingStatus(String bindingStatus) { this.bindingStatus = bindingStatus; }

    public String getFoldingStatus() { return foldingStatus; }
    public void setFoldingStatus(String foldingStatus) { this.foldingStatus = foldingStatus; }

    public String getPerfectBindingStatus() { return perfectBindingStatus; }
    public void setPerfectBindingStatus(String perfectBindingStatus) { this.perfectBindingStatus = perfectBindingStatus; }

    public String getPinStitchingStatus() { return pinStitchingStatus; }
    public void setPinStitchingStatus(String pinStitchingStatus) { this.pinStitchingStatus = pinStitchingStatus; }

    public String getCompleteBookStatus() { return completeBookStatus; }
    public void setCompleteBookStatus(String completeBookStatus) { this.completeBookStatus = completeBookStatus; }

    public Integer getFinalCounter() { return finalCounter; }
    public void setFinalCounter(Integer finalCounter) { this.finalCounter = finalCounter; }

    public Integer getActualPrintedQty() { return actualPrintedQty; }
    public void setActualPrintedQty(Integer actualPrintedQty) { this.actualPrintedQty = actualPrintedQty; }

    public Integer getWastageQty() { return wastageQty; }
    public void setWastageQty(Integer wastageQty) { this.wastageQty = wastageQty; }

    public String getProductionRemarks() { return productionRemarks; }
    public void setProductionRemarks(String productionRemarks) { this.productionRemarks = productionRemarks; }

    public String getOperatorName() { return operatorName; }
    public void setOperatorName(String operatorName) { this.operatorName = operatorName; }

    public String getOperatorSignature() { return operatorSignature; }
    public void setOperatorSignature(String operatorSignature) { this.operatorSignature = operatorSignature; }

    public String getPreparedBy() { return preparedBy; }
    public void setPreparedBy(String preparedBy) { this.preparedBy = preparedBy; }

    public String getCheckedBy() { return checkedBy; }
    public void setCheckedBy(String checkedBy) { this.checkedBy = checkedBy; }

    public String getAuthorizedBy() { return authorizedBy; }
    public void setAuthorizedBy(String authorizedBy) { this.authorizedBy = authorizedBy; }

    public String getSyncStatus() { return syncStatus; }
    public void setSyncStatus(String syncStatus) { this.syncStatus = syncStatus; }

    public int getSyncVersion() { return syncVersion; }
    public void setSyncVersion(int syncVersion) { this.syncVersion = syncVersion; }

    public int getIsDeleted() { return isDeleted; }
    public void setIsDeleted(int isDeleted) { this.isDeleted = isDeleted; }

    public int getIsActive() { return isActive; }
    public void setIsActive(int isActive) { this.isActive = isActive; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}

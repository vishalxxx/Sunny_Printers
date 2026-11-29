package model;

import java.time.LocalDate;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/**
 * Summary projection for listing Job Cards alongside their parent Job and Client details.
 * Job Card status is derived directly from the parent Job's status.
 */
public class JobCardSummary {

    private String uuid;
    private String jobCardNumber;
    private LocalDate cardDate;

    private String jobUuid;
    private String jobCode;
    private String jobTitle;
    private LocalDate jobDate;
    private LocalDate deliveryDate;
    private String jobStatus;

    private String clientUuid;
    private String clientBusinessName;

    private String bindingStatus;
    private String foldingStatus;
    private String perfectBindingStatus;
    private String pinStitchingStatus;
    private String completeBookStatus;

    public JobCardSummary() {}

    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid; }

    public String getJobCardNumber() { return jobCardNumber; }
    public void setJobCardNumber(String jobCardNumber) { this.jobCardNumber = jobCardNumber; }

    public LocalDate getCardDate() { return cardDate; }
    public void setCardDate(LocalDate cardDate) { this.cardDate = cardDate; }

    public String getJobUuid() { return jobUuid; }
    public void setJobUuid(String jobUuid) { this.jobUuid = jobUuid; }

    public String getJobCode() { return jobCode; }
    public void setJobCode(String jobCode) { this.jobCode = jobCode; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public LocalDate getJobDate() { return jobDate; }
    public void setJobDate(LocalDate jobDate) { this.jobDate = jobDate; }

    public LocalDate getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(LocalDate deliveryDate) { this.deliveryDate = deliveryDate; }

    public String getJobStatus() { return jobStatus; }
    public void setJobStatus(String jobStatus) { this.jobStatus = jobStatus; }

    public String getClientUuid() { return clientUuid; }
    public void setClientUuid(String clientUuid) { this.clientUuid = clientUuid; }

    public String getClientBusinessName() { return clientBusinessName; }
    public void setClientBusinessName(String clientBusinessName) { this.clientBusinessName = clientBusinessName; }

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

    private final BooleanProperty selected = new SimpleBooleanProperty(false);
    public BooleanProperty selectedProperty() { return selected; }
    public boolean isSelected() { return selected.get(); }
    public void setSelected(boolean val) { this.selected.set(val); }
}

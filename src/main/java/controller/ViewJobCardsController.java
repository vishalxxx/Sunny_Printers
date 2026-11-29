package controller;

import java.awt.Desktop;
import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;

import model.Client;
import model.Job;
import model.JobCard;
import model.JobCardSummary;
import model.JobItem;
import service.ClientService;
import service.JobCardPdfService;
import service.JobCardService;
import service.JobItemService;
import service.JobService;
import utils.BreadcrumbUtil;
import utils.JobWorkflow;
import utils.NavigationManager;
import utils.Toast;

/**
 * Lists all Job Cards under the Jobs tab with search (Job Number, Job Card No, Job Name, Client)
 * and filters (Client, Date range, Status matching parent Job status).
 */
public class ViewJobCardsController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final ClientService clientService = new ClientService();
    private final JobCardService jobCardService = new JobCardService();
    private final JobService jobService = new JobService();
    private final JobItemService jobItemService = new JobItemService();
    private final JobCardPdfService pdfService = new JobCardPdfService();

    private final ObservableList<JobCardSummary> masterCards = FXCollections.observableArrayList();
    private final ObservableList<JobCardSummary> pagedItems = FXCollections.observableArrayList();
    private FilteredList<JobCardSummary> filteredData;
    private SortedList<JobCardSummary> sortedData;

    private int currentPage = 1;
    private final int pageSize = 20;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "view-job-cards-loader");
        t.setDaemon(true);
        return t;
    });

    @FXML private VBox mainVBox;
    @FXML private HBox breadcrumbContainer;
    @FXML private HBox searchContainer;
    @FXML private TextField searchField;

    @FXML private ComboBox<Client> clientComboBox;
    @FXML private ComboBox<String> statusFilterComboBox;
    @FXML private DatePicker fromDatePicker;
    @FXML private DatePicker toDatePicker;

    @FXML private TableView<JobCardSummary> jobCardsTable;
    @FXML private TableColumn<JobCardSummary, Boolean> selectCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> cardNoCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> jobDetailsCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> dateCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> statusCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> finishingCol;
    @FXML private TableColumn<JobCardSummary, JobCardSummary> actionsCol;

    @FXML private Label paginationInfoLabel;
    @FXML private HBox paginationButtonContainer;
    @FXML private ToggleButton langToggleBtn;
    @FXML private Button printSelectedBtn;

    private final CheckBox selectAllCheckBox = new CheckBox();
    private boolean updatingSelectAll = false;
    private boolean isHindi = true;

    @FXML
    private void initialize() {
        if (mainVBox != null) {
            mainVBox.setOnMouseClicked(e -> mainVBox.requestFocus());
        }

        setupClientComboBox();
        setupTableColumns();

        statusFilterComboBox.getItems().addAll("All", "Draft", "In Progress", "Completed", "Invoiced", "Cancelled");
        statusFilterComboBox.getSelectionModel().selectFirst();
        statusFilterComboBox.valueProperty().addListener((obs, o, n) -> applyFilters());

        clientComboBox.valueProperty().addListener((obs, o, n) -> applyFilters());
        searchField.setOnAction(e -> applyFilters());
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        if (searchField != null && searchContainer != null) {
            searchField.focusedProperty().addListener((obs, o, focused) -> {
                if (focused) searchContainer.getStyleClass().add("search-container-active");
                else searchContainer.getStyleClass().remove("search-container-active");
            });
        }

        setupAutoPopupDatePicker(fromDatePicker);
        setupAutoPopupDatePicker(toDatePicker);
        fromDatePicker.valueProperty().addListener((obs, o, n) -> applyFilters());
        toDatePicker.valueProperty().addListener((obs, o, n) -> applyFilters());

        filteredData = new FilteredList<>(masterCards, p -> true);
        sortedData = new SortedList<>(filteredData);
        sortedData.comparatorProperty().bind(jobCardsTable.comparatorProperty());
        jobCardsTable.setItems(pagedItems);
        sortedData.addListener((javafx.collections.ListChangeListener<JobCardSummary>) c -> {
            currentPage = 1;
            updatePagination();
        });

        jobCardsTable.setRowFactory(tv -> {
            TableRow<JobCardSummary> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openJobCard(row.getItem());
                }
            });
            return row;
        });

        BreadcrumbUtil.populateBreadcrumbs(breadcrumbContainer, null, () -> MainController.getInstance().handleBack(null));

        loadData();
    }

    private void loadData() {
        CompletableFuture
                .supplyAsync(clientService::getAllClients, executor)
                .thenAccept(clients -> Platform.runLater(() -> {
                    if (clients != null) clientComboBox.getItems().setAll(clients);
                }));

        CompletableFuture
                .supplyAsync(jobCardService::getAllJobCards, executor)
                .thenAccept(cards -> Platform.runLater(() -> {
                    masterCards.setAll(cards != null ? cards : List.of());
                    for (JobCardSummary s : masterCards) {
                        s.selectedProperty().addListener((obs, o, n) -> updateSelectionUi());
                    }
                    applyFilters();
                    updateSelectionUi();
                }));
    }

    private void setupClientComboBox() {
        clientComboBox.setEditable(false);
        clientComboBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Client item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "Select Client" : item.getBusinessName());
            }
        });
        clientComboBox.setCellFactory(cb -> new ListCell<>() {
            @Override
            protected void updateItem(Client item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getBusinessName() + " (" + item.getClientName() + ")");
            }
        });
    }

    private void setupTableColumns() {
        // 0. Select All & Row Checkbox
        selectAllCheckBox.setFocusTraversable(false);
        selectAllCheckBox.setTooltip(new Tooltip("Select All"));
        selectAllCheckBox.setOnAction(e -> {
            if (updatingSelectAll) return;
            boolean sel = selectAllCheckBox.isSelected();
            for (JobCardSummary s : filteredData) {
                if (s != null) s.setSelected(sel);
            }
            updateSelectionUi();
        });
        selectCol.setGraphic(selectAllCheckBox);
        selectCol.setCellValueFactory(cd -> cd.getValue() != null
                ? cd.getValue().selectedProperty()
                : new javafx.beans.property.SimpleBooleanProperty(false));
        selectCol.setCellFactory(col -> new TableCell<>() {
            private final CheckBox cb = new CheckBox();
            private final HBox box = new HBox(cb);
            private javafx.beans.property.BooleanProperty boundProp;
            {
                box.setAlignment(Pos.CENTER);
                cb.setFocusTraversable(false);
            }
            @Override
            protected void updateItem(Boolean item, boolean empty) {
                super.updateItem(item, empty);
                if (boundProp != null) {
                    cb.selectedProperty().unbindBidirectional(boundProp);
                    boundProp = null;
                }
                JobCardSummary rowItem = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || rowItem == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    boundProp = rowItem.selectedProperty();
                    cb.selectedProperty().bindBidirectional(boundProp);
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        // 1. Job Card No
        cardNoCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        cardNoCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                VBox box = new VBox(2);
                box.setAlignment(Pos.CENTER_LEFT);
                Label cardLbl = new Label(nvl(item.getJobCardNumber()));
                cardLbl.setStyle("-fx-font-weight: 700; -fx-text-fill: #00897B; -fx-font-size: 12px;");
                Label jobNoLbl = new Label("Job: " + nvl(item.getJobCode()));
                jobNoLbl.setStyle("-fx-text-fill: #6B5E57; -fx-font-size: 11px; -fx-font-weight: 600;");
                box.getChildren().addAll(cardLbl, jobNoLbl);
                setGraphic(box);
                setText(null);
            }
        });

        // 2. Job & Client Details
        jobDetailsCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        jobDetailsCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                VBox box = new VBox(2);
                box.setAlignment(Pos.CENTER_LEFT);
                Label titleLbl = new Label(nvl(item.getJobTitle()));
                titleLbl.setStyle("-fx-font-weight: 700; -fx-text-fill: #3E312D; -fx-font-size: 12.5px;");
                Label clientLbl = new Label(nvl(item.getClientBusinessName()));
                clientLbl.setStyle("-fx-text-fill: #8B7E74; -fx-font-size: 11px;");
                box.getChildren().addAll(titleLbl, clientLbl);
                setGraphic(box);
                setText(null);
            }
        });

        // 3. Date
        dateCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        dateCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                LocalDate d = item.getJobDate() != null ? item.getJobDate() : item.getCardDate();
                Label lbl = new Label(d != null ? DATE_FMT.format(d) : "-");
                lbl.setStyle("-fx-text-fill: #3E312D; -fx-font-size: 11.5px;");
                setGraphic(lbl);
                setText(null);
            }
        });

        // 4. Status (same as parent Job status)
        statusCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                String rawStatus = item.getJobStatus() != null ? item.getJobStatus() : "Draft";
                JobWorkflow.Major major = JobWorkflow.majorFromJobStatus(rawStatus);
                String bg;
                String fg;
                switch (major) {
                    case PROCESSING -> { bg = "#E6F7FF"; fg = "#096DD9"; }
                    case COMPLETED  -> { bg = "#F6FFED"; fg = "#389E0D"; }
                    case INVOICE    -> { bg = "#F9F0FF"; fg = "#531DAB"; }
                    case CANCELLED  -> { bg = "#FFF1F0"; fg = "#CF1322"; }
                    default         -> { bg = "#F5F3EF"; fg = "#6B5E57"; }
                }
                Label badge = new Label(rawStatus);
                badge.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg + ";"
                        + "-fx-font-weight: 700; -fx-font-size: 11px; -fx-padding: 3 10; -fx-background-radius: 12;");
                setGraphic(badge);
                setText(null);
            }
        });

        // 5. Finishing Progress summary
        finishingCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        finishingCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                int completed = countCompleted(item);
                int inProg = countInProgress(item);
                String text = completed + "/5 Done" + (inProg > 0 ? " • " + inProg + " Active" : "");
                Label lbl = new Label(text);
                lbl.setStyle("-fx-text-fill: " + (completed == 5 ? "#389E0D" : "#6B5E57") + "; -fx-font-size: 11px; -fx-font-weight: 600;");
                setGraphic(lbl);
                setText(null);
            }
        });

        // 6. Actions
        actionsCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        actionsCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(JobCardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                HBox root = new HBox(6);
                root.setAlignment(Pos.CENTER_LEFT);

                Button openBtn = new Button("Open");
                openBtn.getStyleClass().addAll("row-action-btn-primary", "row-action-blue");
                openBtn.setOnAction(e -> openJobCard(item));

                Button pdfBtn = new Button();
                pdfBtn.getStyleClass().addAll("row-action-btn", "row-btn-teal");
                pdfBtn.setGraphic(createIcon("M14 2H6c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z", "#00897B"));
                pdfBtn.setTooltip(new Tooltip("Download PDF"));
                pdfBtn.setOnAction(e -> exportPdf(item, false));

                Button printBtn = new Button();
                printBtn.getStyleClass().addAll("row-action-btn", "row-btn-orange");
                printBtn.setGraphic(createIcon("M19 8H5c-1.66 0-3 1.34-3 3v6h4v4h12v-4h4v-6c0-1.66-1.34-3-3-3zm-3 11H8v-5h8v5zm3-7c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm-1-9H6v4h12V3z", "#FA8C16"));
                printBtn.setTooltip(new Tooltip("Print Job Card"));
                printBtn.setOnAction(e -> exportPdf(item, true));

                root.getChildren().addAll(openBtn, pdfBtn, printBtn);
                setGraphic(root);
                setText(null);
            }
        });

        jobCardsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    private void applyFilters() {
        if (filteredData == null) return;
        String keyword = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        Client selectedClient = clientComboBox.getValue();
        String statusFilter = statusFilterComboBox.getValue();
        LocalDate from = fromDatePicker.getValue();
        LocalDate to = toDatePicker.getValue();

        filteredData.setPredicate(item -> {
            if (item == null) return false;

            boolean matchesKeyword = keyword.isEmpty()
                    || (item.getJobCode() != null && item.getJobCode().toLowerCase().contains(keyword))
                    || (item.getJobCardNumber() != null && item.getJobCardNumber().toLowerCase().contains(keyword))
                    || (item.getJobTitle() != null && item.getJobTitle().toLowerCase().contains(keyword))
                    || (item.getClientBusinessName() != null && item.getClientBusinessName().toLowerCase().contains(keyword));

            boolean matchesClient = selectedClient == null
                    || (item.getClientUuid() != null && item.getClientUuid().equals(selectedClient.getClientUuid()));

            boolean matchesStatus = true;
            if (statusFilter != null && !"All".equals(statusFilter)) {
                if (item.getJobStatus() == null) {
                    matchesStatus = false;
                } else {
                    JobWorkflow.Major filterMajor = JobWorkflow.majorFromJobStatus(statusFilter);
                    JobWorkflow.Major jobMajor = JobWorkflow.majorFromJobStatus(item.getJobStatus());
                    matchesStatus = (filterMajor == jobMajor);
                }
            }

            boolean matchesDate = true;
            LocalDate refDate = item.getJobDate() != null ? item.getJobDate() : item.getCardDate();
            if (from != null && (refDate == null || refDate.isBefore(from))) matchesDate = false;
            if (to != null && (refDate == null || refDate.isAfter(to))) matchesDate = false;

            return matchesKeyword && matchesClient && matchesStatus && matchesDate;
        });
        updateSelectionUi();
    }

    @FXML
    private void clearFilters() {
        searchField.clear();
        clientComboBox.getSelectionModel().clearSelection();
        statusFilterComboBox.getSelectionModel().selectFirst();
        fromDatePicker.setValue(null);
        toDatePicker.setValue(null);
        applyFilters();
    }

    private void updatePagination() {
        int totalItems = sortedData.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / pageSize));
        if (currentPage > totalPages) currentPage = totalPages;

        int fromIdx = totalItems == 0 ? 0 : (currentPage - 1) * pageSize;
        int toIdx = Math.min(fromIdx + pageSize, totalItems);
        pagedItems.setAll(sortedData.subList(fromIdx, toIdx));

        if (paginationInfoLabel != null) {
            paginationInfoLabel.setText(totalItems == 0
                    ? "Showing 0 to 0 of 0 job cards"
                    : "Showing " + (fromIdx + 1) + " to " + toIdx + " of " + totalItems + " job cards");
        }

        if (paginationButtonContainer != null) {
            paginationButtonContainer.getChildren().clear();
            Button prev = new Button("<");
            prev.getStyleClass().add("page-btn");
            prev.setDisable(currentPage <= 1);
            prev.setOnAction(e -> { currentPage--; updatePagination(); });
            paginationButtonContainer.getChildren().add(prev);

            Label pageLbl = new Label("Page " + currentPage + " / " + totalPages);
            pageLbl.setStyle("-fx-text-fill: #6B5E57; -fx-font-size: 12px; -fx-padding: 0 8;");
            paginationButtonContainer.getChildren().add(pageLbl);

            Button next = new Button(">");
            next.getStyleClass().add("page-btn");
            next.setDisable(currentPage >= totalPages);
            next.setOnAction(e -> { currentPage++; updatePagination(); });
            paginationButtonContainer.getChildren().add(next);
        }
    }

    private void openJobCard(JobCardSummary summary) {
        if (summary == null || summary.getJobUuid() == null) return;
        try {
            Job job = jobService.getJobByUuid(summary.getJobUuid());
            if (job == null) {
                toast("❌ Parent job not found.");
                return;
            }
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/job_card.fxml"));
            Parent view = loader.load();
            JobCardController controller = loader.getController();
            String clientName = nvl(summary.getClientBusinessName());
            controller.openForJob(job, clientName);

            NavigationManager.getInstance().push("/fxml/job_card.fxml", "Job Card", "Job Card: " + nvl(summary.getJobCode()), "jobsSidebar");
            NavigationManager.getInstance().updateCurrentState(view, controller);
            MainController.getInstance().setCenterView(view);
        } catch (Exception ex) {
            ex.printStackTrace();
            toast("❌ Failed to open Job Card: " + ex.getMessage());
        }
    }

    private void updateSelectionUi() {
        long selectedCount = filteredData == null ? 0 : filteredData.stream().filter(JobCardSummary::isSelected).count();
        long totalCount = filteredData == null ? 0 : filteredData.size();

        if (printSelectedBtn != null) {
            printSelectedBtn.setText("Print Selected (" + selectedCount + ")");
            printSelectedBtn.setDisable(selectedCount == 0);
        }

        updatingSelectAll = true;
        try {
            selectAllCheckBox.setSelected(totalCount > 0 && selectedCount == totalCount);
        } finally {
            updatingSelectAll = false;
        }
    }

    @FXML
    private void handlePrintSelected() {
        List<JobCardSummary> selected = filteredData.stream()
                .filter(JobCardSummary::isSelected)
                .toList();
        if (selected.isEmpty()) {
            toast("Select at least one Job Card to print.");
            return;
        }

        toast("Preparing " + selected.size() + " Job Card(s) for printing...");
        CompletableFuture.runAsync(() -> {
            try {
                List<JobCardPdfService.BatchEntry> entries = new java.util.ArrayList<>();
                for (JobCardSummary s : selected) {
                    Job job = jobService.getJobByUuid(s.getJobUuid());
                    JobCard card = jobCardService.getCardForJob(s.getJobUuid());
                    if (job != null && card != null) {
                        List<JobItem> items = jobItemService.getJobItems(job.getUuid());
                        entries.add(new JobCardPdfService.BatchEntry(job, card, items, nvl(s.getClientBusinessName())));
                    }
                }
                if (entries.isEmpty()) {
                    Platform.runLater(() -> toast("❌ No valid Job Cards found to print."));
                    return;
                }
                File batchPdf = pdfService.generateBatch(entries, resolveLogoPath(), isHindi);
                if (batchPdf != null && batchPdf.exists() && Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().print(batchPdf);
                    Platform.runLater(() -> toast("Sent " + entries.size() + " Job Card(s) to printer 🖨️"));
                }
            } catch (Exception e) {
                Platform.runLater(() -> toast("❌ Batch print failed: " + e.getMessage()));
            }
        }, executor);
    }

    @FXML
    private void handleLanguageToggle() {
        isHindi = langToggleBtn != null && langToggleBtn.isSelected();
        if (langToggleBtn != null) {
            langToggleBtn.setText(isHindi ? "Language: हिन्दी" : "Language: English");
            langToggleBtn.setStyle(isHindi
                    ? "-fx-background-color: #00897B; -fx-text-fill: white; -fx-font-weight: 700; -fx-background-radius: 6; -fx-padding: 7 14; -fx-cursor: hand;"
                    : "-fx-background-color: #CD7B4E; -fx-text-fill: white; -fx-font-weight: 700; -fx-background-radius: 6; -fx-padding: 7 14; -fx-cursor: hand;");
        }
    }

    private void exportPdf(JobCardSummary summary, boolean print) {
        if (summary == null || summary.getJobUuid() == null) return;
        CompletableFuture.runAsync(() -> {
            try {
                Job job = jobService.getJobByUuid(summary.getJobUuid());
                JobCard card = jobCardService.getCardForJob(summary.getJobUuid());
                if (job == null || card == null) {
                    Platform.runLater(() -> toast("❌ Job Card data not found."));
                    return;
                }
                List<JobItem> items = jobItemService.getJobItems(job.getUuid());
                File pdf = pdfService.generate(job, card, items, nvl(summary.getClientBusinessName()), resolveLogoPath(), isHindi);
                if (pdf != null && pdf.exists() && Desktop.isDesktopSupported()) {
                    if (print) {
                        Desktop.getDesktop().print(pdf);
                        Platform.runLater(() -> toast("Sending to printer... 🖨️"));
                    } else {
                        Desktop.getDesktop().open(pdf);
                        Platform.runLater(() -> toast("PDF saved: " + pdf.getName() + " ✓"));
                    }
                }
            } catch (Exception e) {
                Platform.runLater(() -> toast("❌ Operation failed: " + e.getMessage()));
            }
        }, executor);
    }

    private String resolveLogoPath() {
        File f = new File(System.getProperty("user.home"), ".sunnyprinters/logo.png");
        if (f.exists()) return f.getAbsolutePath();
        f = new File(System.getProperty("user.home"), ".sunnyprinters/logo.jpg");
        if (f.exists()) return f.getAbsolutePath();
        return null;
    }

    private void setupAutoPopupDatePicker(DatePicker dp) {
        if (dp == null) return;
        dp.setEditable(false);
        dp.setOnMouseClicked(e -> dp.show());
    }

    private static int countCompleted(JobCardSummary s) {
        int c = 0;
        if ("COMPLETED".equalsIgnoreCase(s.getBindingStatus())) c++;
        if ("COMPLETED".equalsIgnoreCase(s.getFoldingStatus())) c++;
        if ("COMPLETED".equalsIgnoreCase(s.getPerfectBindingStatus())) c++;
        if ("COMPLETED".equalsIgnoreCase(s.getPinStitchingStatus())) c++;
        if ("COMPLETED".equalsIgnoreCase(s.getCompleteBookStatus())) c++;
        return c;
    }

    private static int countInProgress(JobCardSummary s) {
        int c = 0;
        if ("IN_PROGRESS".equalsIgnoreCase(s.getBindingStatus())) c++;
        if ("IN_PROGRESS".equalsIgnoreCase(s.getFoldingStatus())) c++;
        if ("IN_PROGRESS".equalsIgnoreCase(s.getPerfectBindingStatus())) c++;
        if ("IN_PROGRESS".equalsIgnoreCase(s.getPinStitchingStatus())) c++;
        if ("IN_PROGRESS".equalsIgnoreCase(s.getCompleteBookStatus())) c++;
        return c;
    }

    private static StackPane createIcon(String svgPathData, String colorHex) {
        SVGPath svg = new SVGPath();
        svg.setContent(svgPathData);
        svg.setFill(Color.web(colorHex));
        svg.setScaleX(0.65);
        svg.setScaleY(0.65);
        StackPane pane = new StackPane(svg);
        pane.setMinSize(16, 16);
        pane.setPrefSize(16, 16);
        return pane;
    }

    private void toast(String msg) {
        try {
            Stage stage = (Stage) ((Node) searchField).getScene().getWindow();
            Toast.show(stage, msg);
        } catch (Exception ignored) {
            System.out.println("[ViewJobCards] " + msg);
        }
    }

    private static String nvl(String v) {
        return (v == null || v.isBlank()) ? "-" : v;
    }
}

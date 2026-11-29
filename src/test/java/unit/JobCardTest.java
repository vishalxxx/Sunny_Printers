package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import model.Job;
import model.JobCard;
import model.JobItem;
import repository.JobCardRepository;
import service.JobCardPdfService;
import service.JobCardService;
import utils.DBConnection;
import utils.TestDatabaseHelper;

@Tag("unit")
public class JobCardTest {

    private static String dbUrl;

    @BeforeAll
    public static void setup() throws Exception {
        dbUrl = TestDatabaseHelper.createIsolatedDb("JobCardTest");
        DBConnection.setTestDatabaseUrl(dbUrl);
        try (Connection con = DBConnection.getConnection()) {
            JobCardRepository.ensureSchema(con);
        }
    }

    @AfterAll
    public static void tearDown() {
        DBConnection.clearTestDatabaseUrl();
        TestDatabaseHelper.cleanupTestDir();
    }

    @Test
    public void testGenerateUpdateAndPdf() throws Exception {
        String jobUuid = UUID.randomUUID().toString();
        String clientUuid = UUID.randomUUID().toString();
        String printItemUuid = UUID.randomUUID().toString();
        String paperItemUuid = UUID.randomUUID().toString();

        // Seed minimal client, job, job_items, printing_items, paper_items
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO clients (uuid, client_code, business_name, client_name) VALUES (?, ?, ?, ?)")) {
                ps.setString(1, clientUuid);
                ps.setString(2, "CL-001");
                ps.setString(3, "Acme Books Pvt Ltd");
                ps.setString(4, "Ramesh Kumar");
                ps.executeUpdate();
            }

            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO jobs (uuid, client_uuid, job_code, job_title, job_date, status) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, jobUuid);
                ps.setString(2, clientUuid);
                ps.setString(3, "JOB-2026-001");
                ps.setString(4, "Annual Report Printing");
                ps.setString(5, LocalDate.now().toString());
                ps.setString(6, "In Progress");
                ps.executeUpdate();
            }

            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO job_items (uuid, job_uuid, type, description, amount) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, printItemUuid);
                ps.setString(2, jobUuid);
                ps.setString(3, "Printing");
                ps.setString(4, "4/C Offset Printing");
                ps.setDouble(5, 5000.0);
                ps.executeUpdate();

                ps.setString(1, paperItemUuid);
                ps.setString(2, jobUuid);
                ps.setString(3, "Paper");
                ps.setString(4, "Art Paper 170 GSM");
                ps.setDouble(5, 3000.0);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO printing_items (uuid, job_item_uuid, qty, units, sets, color, side) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, printItemUuid);
                ps.setInt(3, 2500);
                ps.setString(4, "18x25");
                ps.setString(5, "4");
                ps.setString(6, "4/C");
                ps.setString(7, "S/S");
                ps.executeUpdate();
            }

            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO paper_items (uuid, job_item_uuid, qty, units, size, gsm, type) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, paperItemUuid);
                ps.setInt(3, 2600);
                ps.setString(4, "Sheets");
                ps.setString(5, "20x30");
                ps.setString(6, "170");
                ps.setString(7, "Art Paper");
                ps.executeUpdate();
            }

            // Seed binding item with qty + units + process
            String bindingItemUuid = UUID.randomUUID().toString();
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO job_items (uuid, job_uuid, type, description, amount) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, bindingItemUuid);
                ps.setString(2, jobUuid);
                ps.setString(3, "Binding");
                ps.setString(4, "1000 Books Perfect Binding");
                ps.setDouble(5, 1500.0);
                ps.executeUpdate();
            }
            new repository.BindingItemRepository().save(con, bindingItemUuid, new model.Binding() {{
                setQty(1000);
                setUnits("Books");
                setProcess("Perfect Binding");
                setRate(1.5);
                setAmount(1500.0);
            }});

            // Seed CTP item with qty + backing
            String ctpItemUuid = UUID.randomUUID().toString();
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO job_items (uuid, job_uuid, type, description, amount) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, ctpItemUuid);
                ps.setString(2, jobUuid);
                ps.setString(3, "CTP");
                ps.setString(4, "CTP Plate 4 pcs Paper Backing");
                ps.setDouble(5, 800.0);
                ps.executeUpdate();
            }
            new repository.CtpItemRepository().save(con, ctpItemUuid, new model.CtpPlate() {{
                setQty(4);
                setBacking("Paper Backing");
                setAmount(800.0);
            }});

            // Seed Lamination item (qty + unit + size + type + side)
            String lamItemUuid = UUID.randomUUID().toString();
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO job_items (uuid, job_uuid, type, description, amount) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, lamItemUuid);
                ps.setString(2, jobUuid);
                ps.setString(3, "Lamination");
                ps.setString(4, "Lamination 1000 Sheet 18x23 Gloss Single");
                ps.setDouble(5, 900.0);
                ps.executeUpdate();
            }
            new repository.LaminationItemRepository().save(con, lamItemUuid, new model.Lamination() {{
                setQty(1000);
                setUnit("Sheet");
                setSize("18x23");
                setType("Gloss");
                setSide("Single");
                setAmount(900.0);
            }});
        }

        Job job = new Job();
        job.setUuid(jobUuid);
        job.setClientUuid(clientUuid);
        job.setJobCode("JOB-2026-001");
        job.setJobTitle("Annual Report Printing");
        job.setJobDate(LocalDate.now());

        JobItem pi = new JobItem();
        pi.setUuid(printItemUuid);
        pi.setJobUuid(jobUuid);
        pi.setType("Printing");

        JobItem pai = new JobItem();
        pai.setUuid(paperItemUuid);
        pai.setJobUuid(jobUuid);
        pai.setType("Paper");

        List<JobItem> items = new java.util.ArrayList<>(List.of(pi, pai));
        // Include CTP item so JobCardService pre-populates CTP qty + backing
        try (Connection con = DBConnection.getConnection();
             var ps = con.prepareStatement("SELECT uuid FROM job_items WHERE job_uuid = ? AND type = 'CTP'");
             var rs = (ps.executeQuery())) {
            // handled via JobItemService below
        }
        items = new service.JobItemService().getJobItems(jobUuid);

        JobCardService service = new JobCardService();
        JobCard card = service.generateOrGet(job, items);

        assertNotNull(card);
        assertNotNull(card.getUuid());
        assertEquals("JOB-2026-001", card.getJobCardNumber());
        assertEquals("S/S", card.getPrintingType());
        assertEquals("4", card.getPrintingSet());
        assertEquals("4/C", card.getSetColour());
        assertEquals("4 + Paper Backing", card.getCtpPlates());
        assertEquals("2600 Sheets 20x30 170 GSM Art Paper", card.getPaperSpecifications());

        // Second call returns the exact same card (1-to-1 per job)
        JobCard second = service.generateOrGet(job, items);
        assertEquals(card.getUuid(), second.getUuid());
        assertEquals(card.getJobCardNumber(), second.getJobCardNumber());

        // Update production fields & finishing workflow
        card.setMachineName("Heidelberg SM-74");
        card.setMachineSize("20x29");
        card.setBindingStatus("IN_PROGRESS");
        card.setFoldingStatus("COMPLETED");
        card.setFinalCounter(2550);
        card.setActualPrintedQty(2500);
        card.setWastageQty(50);
        card.setOperatorName("Suresh");
        card.setPreparedBy("Admin");
        assertTrue(service.save(card));

        JobCard reloaded = service.getCardForJob(jobUuid);
        assertNotNull(reloaded);
        assertEquals("Heidelberg SM-74", reloaded.getMachineName());
        assertEquals("IN_PROGRESS", reloaded.getBindingStatus());
        assertEquals("COMPLETED", reloaded.getFoldingStatus());
        assertEquals(2500, reloaded.getActualPrintedQty());

        // Verify listing query returns job card with parent job status, client name, and job code
        var allCards = service.getAllJobCards();
        assertFalse(allCards.isEmpty());
        var listed = allCards.stream()
                .filter(c -> c.getUuid().equals(reloaded.getUuid()))
                .findFirst()
                .orElseThrow();
        assertEquals("JOB-2026-001", listed.getJobCode());
        assertEquals("Acme Books Pvt Ltd", listed.getClientBusinessName());
        assertEquals("In Progress", listed.getJobStatus());
        assertEquals("IN_PROGRESS", listed.getBindingStatus());
        assertEquals("COMPLETED", listed.getFoldingStatus());

        // Generate PDF in both Hindi and English
        JobCardPdfService pdfService = new JobCardPdfService();
        File pdfHi = pdfService.generate(job, reloaded, items, "Acme Books Pvt Ltd", null, true);
        assertNotNull(pdfHi);
        assertTrue(pdfHi.exists());
        assertTrue(pdfHi.length() > 1000);
        pdfHi.delete();

        File pdfEn = pdfService.generate(job, reloaded, items, "Acme Books Pvt Ltd", null, false);
        assertNotNull(pdfEn);
        assertTrue(pdfEn.exists());
        assertTrue(pdfEn.length() > 1000);
        pdfEn.delete();

        // Generate multi-page batch PDF for printing all selected at once
        File batchPdf = pdfService.generateBatch(
                List.of(
                        new JobCardPdfService.BatchEntry(job, reloaded, items, "Acme Books Pvt Ltd"),
                        new JobCardPdfService.BatchEntry(job, reloaded, items, "Acme Books Pvt Ltd")
                ),
                null,
                true);
        assertNotNull(batchPdf);
        assertTrue(batchPdf.exists());
        assertTrue(batchPdf.length() > 1500);
        batchPdf.delete();
    }
}

package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import model.Client;
import model.Invoice;
import model.InvoiceJob;
import model.InvoiceMaster;
import model.Job;
import model.MasterDocumentSeries;
import model.Paper;
import repository.ClientRepository;
import repository.JobCardRepository;
import repository.JobRepository;
import service.InvoiceMasterService;
import service.JobItemService;
import service.JobService;
import utils.DBConnection;
import utils.TestDatabaseHelper;

/**
 * Phase 8 Regression Test Suite (isolated SQLite test DB).
 */
@Tag("unit")
public class Phase8BugFixRegressionTest {

    private static String dbUrl;

    private final ClientRepository clientRepo = new ClientRepository();
    private final JobRepository jobRepo = new JobRepository();
    private final JobService jobService = new JobService();
    private final JobItemService jobItemService = new JobItemService();
    private final InvoiceMasterService invoiceService = new InvoiceMasterService();

    @BeforeAll
    static void setup() throws Exception {
        dbUrl = TestDatabaseHelper.createIsolatedDb("Phase8BugFixRegressionTest");
        DBConnection.setTestDatabaseUrl(dbUrl);
        try (Connection con = DBConnection.getConnection()) {
            JobCardRepository.ensureSchema(con);
        }
    }

    @AfterAll
    static void tearDown() {
        DBConnection.clearTestDatabaseUrl();
    }

    private String createTestInvoice(double total) throws Exception {
        Client c = new Client("Reg Client Co", "Reg Client", "98400" + (System.nanoTime() % 100000),
                "", "", "27AABCU9603R1ZM", "", "Mumbai", "", "");
        c.setState("Maharashtra");
        c.setClientType("Regular");
        assertTrue(clientRepo.save(c));

        Job j = new Job();
        j.setUuid(UUID.randomUUID().toString());
        j.setClientUuid(c.getClientUuid());
        j.setJobCode("SP/JOB/26-27/" + (System.nanoTime() % 100000));
        j.setJobTitle("Regression Job");
        j.setJobDate(LocalDate.now());
        j.setStatus("Completed");
        try (Connection con = DBConnection.getConnection()) {
            jobRepo.insertJob(con, j);
        }

        Paper paper = new Paper();
        paper.setType("Art Paper");
        paper.setQty(100);
        paper.setUnits("Sheets");
        paper.setAmount(total);
        jobItemService.addJobItem(j.getUuid(), paper);

        Invoice inv = new Invoice();
        inv.setClientId(c.getClientUuid());
        inv.setClientName(c.getBusinessName());
        inv.setInvoiceDate(LocalDate.now());
        inv.setGrandTotal(total);
        inv.setTotalAfterTax(total);
        inv.setRoundOff(0.0);
        inv.setMasterDocumentSeries(MasterDocumentSeries.PROFORMA_INVOICE);

        InvoiceJob ij = new InvoiceJob();
        ij.setJobUuid(j.getUuid());
        ij.setJobNo(j.getJobNo());
        ij.setJobName(j.getJobTitle());
        inv.addJob(ij);

        return invoiceService.saveGeneratedInvoice(inv, "JOB_SPECIFIC", "ISSUED", null);
    }

    @Test
    @DisplayName("REG-007 & REG-008: Multiple payments accumulate and update payment_status to PAID")
    void testReg007And008PaymentAccumulationAndStatus() throws Exception {
        String invUuid = createTestInvoice(1000.0);

        // Payment 1: 400
        invoiceService.registerPayment(invUuid, 400.0, 1000.0);
        InvoiceMaster after1 = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(400.0, after1.getPaidAmount(), 0.01);
        assertEquals(600.0, after1.getDueAmount(), 0.01);
        assertEquals("PARTIAL_PAID", after1.getPaymentStatus());

        // Payment 2: 600 -> total 1000
        invoiceService.registerPayment(invUuid, 600.0, 1000.0);
        InvoiceMaster after2 = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(1000.0, after2.getPaidAmount(), 0.01);
        assertEquals(0.0, after2.getDueAmount(), 0.01);
        assertEquals("PAID", after2.getPaymentStatus());

        // Negative / zero / missing invoice checks
        assertThrows(IllegalArgumentException.class, () -> invoiceService.registerPayment(invUuid, 0.0, 1000.0));
        assertThrows(IllegalArgumentException.class, () -> invoiceService.registerPayment(invUuid, -50.0, 1000.0));
        assertThrows(IllegalArgumentException.class, () -> invoiceService.registerPayment("", 100.0, 1000.0));
        assertThrows(RuntimeException.class, () -> invoiceService.registerPayment("non-existent-uuid", 100.0, 1000.0));

        // Overpayment clamps due at 0 and stays PAID
        String invOverUuid = createTestInvoice(500.0);
        invoiceService.registerPayment(invOverUuid, 700.0, 500.0);
        InvoiceMaster over = invoiceService.getInvoiceByUuid(invOverUuid);
        assertEquals(700.0, over.getPaidAmount(), 0.01);
        assertEquals(0.0, over.getDueAmount(), 0.01);
        assertEquals("PAID", over.getPaymentStatus());
    }

    @Test
    @DisplayName("REG-001..005: Draft Job removal & mandatory Client + Job Name validation")
    void testReg001To005JobCreationValidation() throws Exception {
        // REG-001: Separate unvalidated createDraftJob / insertDraftJob methods removed
        assertThrows(NoSuchMethodException.class, () -> JobService.class.getMethod("createDraftJob"));
        assertThrows(NoSuchMethodException.class, () -> JobRepository.class.getMethod("insertDraftJob", Connection.class));

        // REG-002: Job creation without Client rejected
        assertThrows(IllegalArgumentException.class, () -> jobService.createJob("", "Valid Name", LocalDate.now()));
        assertThrows(IllegalArgumentException.class, () -> jobService.createJob(null, "Valid Name", LocalDate.now()));

        // REG-003: Job creation without Job Name rejected
        Client c = new Client("Valid Client Co", "Valid Client", "9850011223", "", "", "", "", "Delhi", "", "");
        c.setClientType("Unregistered");
        assertTrue(clientRepo.save(c));
        assertThrows(IllegalArgumentException.class, () -> jobService.createJob(c.getClientUuid(), "", LocalDate.now()));
        assertThrows(IllegalArgumentException.class, () -> jobService.createJob(c.getClientUuid(), "   ", LocalDate.now()));

        // REG-004: Non-existent Client UUID rejected
        assertThrows(IllegalArgumentException.class, () -> jobService.createJob("non-existent-client-uuid", "Brochure", LocalDate.now()));

        // REG-005: Valid existing Client & Job Name succeed with automatic DRAFT status
        Job created = jobService.createJob(c.getClientUuid(), "Annual Brochure", LocalDate.now());
        assertNotNull(created.getUuid());
        assertEquals("DRAFT", created.getStatus());
        assertEquals("Annual Brochure", created.getJobTitle());
        assertEquals(c.getClientUuid(), created.getClientUuid());
    }

    @Test
    @DisplayName("REG-014..016: Fresh DB init includes printing_items.size and job_cards without separate ensureSchema")
    void testReg014To016FreshDbInitAndPrintingAndJobCard() throws Exception {
        String freshUrl = TestDatabaseHelper.createIsolatedDb("FreshInitRegTest");
        DBConnection.setTestDatabaseUrl(freshUrl);
        try (Connection con = DBConnection.getConnection()) {
            // REG-014: verify printing_items.size and job_cards exist immediately after initialize()
            boolean hasSize = false;
            try (var rs = con.createStatement().executeQuery("PRAGMA table_info(printing_items)")) {
                while (rs.next()) {
                    if ("size".equalsIgnoreCase(rs.getString("name"))) hasSize = true;
                }
            }
            assertTrue(hasSize, "BUG-007: printing_items must have size column on fresh DB init");

            Client c = new Client("Fresh Co", "Fresh Client", "9860011223", "", "", "", "", "Delhi", "", "");
            c.setClientType("Unregistered");
            assertTrue(clientRepo.save(c));
            Job j = jobService.createJob(c.getClientUuid(), "Fresh Printing Job", LocalDate.now());

            // REG-015: insert printing item with size on fresh DB
            model.Printing p = new model.Printing();
            p.setSize("23x36");
            p.setQty(500);
            p.setUnits("Sheets");
            p.setColor("4/C");
            p.setSide("S/S");
            p.setAmount(1500.0);
            jobItemService.addJobItem(j.getUuid(), p);
            assertEquals(1500.0, jobService.getSumJobItemsAmountForJobUuids(java.util.List.of(j.getUuid())), 0.01);

            // REG-016: generate Job Card on fresh DB without separate ensureSchema()
            service.JobCardService jcService = new service.JobCardService();
            model.JobCard card = jcService.generateOrGet(j, jobItemService.getJobItems(j.getUuid()));
            assertNotNull(card);
            assertNotNull(card.getUuid());
        } finally {
            DBConnection.setTestDatabaseUrl(dbUrl);
        }
    }

    @Test
    @DisplayName("REG-006: Valid and invalid job status transitions")
    void testReg006JobStatusTransitions() throws Exception {
        Client c = new Client("Status Co", "Status Client", "9870011223", "", "", "", "", "Delhi", "", "");
        c.setClientType("Unregistered");
        assertTrue(clientRepo.save(c));

        Job j = jobService.createJob(c.getClientUuid(), "Lifecycle Job", LocalDate.now());
        assertEquals("DRAFT", j.getStatus());

        // Valid: DRAFT -> In Progress -> Completed
        jobService.updateJobStatus(j.getUuid(), "In Progress");
        assertEquals("In Progress", jobService.getJobByUuid(j.getUuid()).getStatus());
        jobService.updateJobStatus(j.getUuid(), "Completed");
        assertEquals("Completed", jobService.getJobByUuid(j.getUuid()).getStatus());

        // Invalid: Completed -> DRAFT, unsupported status, Cancelled -> Completed
        assertThrows(IllegalStateException.class, () -> jobService.updateJobStatus(j.getUuid(), "DRAFT"));
        assertThrows(IllegalArgumentException.class, () -> jobService.updateJobStatus(j.getUuid(), "UNKNOWN_STATE"));

        jobService.updateJobStatus(j.getUuid(), "Cancelled");
        assertThrows(IllegalStateException.class, () -> jobService.updateJobStatus(j.getUuid(), "Completed"));
    }

    @Test
    @DisplayName("REG-009 & REG-017: Invoice void status consistency and Draft Invoice preserved")
    void testReg009And017InvoiceVoidAndDraftPreserved() throws Exception {
        String draftUuid = createTestInvoice(1200.0);
        // REG-017: Draft Invoice functionality remains operational
        InvoiceMaster draft = invoiceService.getInvoiceByUuid(draftUuid);
        assertNotNull(draft);
        assertEquals("ISSUED", draft.getStatus()); // Proforma ISSUED or GST DRAFT

        Client c = new Client("Void Co", "Void Client", "9870044556", "", "", "27AABCU9603R1ZM", "", "Mumbai", "", "");
        c.setState("Maharashtra");
        c.setClientType("Regular");
        assertTrue(clientRepo.save(c));
        Job j = jobService.createJob(c.getClientUuid(), "Void GST Job", LocalDate.now());
        jobService.updateJobStatus(j.getUuid(), "Completed");
        Invoice gst = new Invoice();
        gst.setClientId(c.getClientUuid());
        gst.setClientName(c.getBusinessName());
        gst.setInvoiceDate(LocalDate.now());
        gst.setGrandTotal(1000.0);
        gst.setTotalAfterTax(1000.0);
        gst.setRoundOff(0.0);
        gst.setMasterDocumentSeries(MasterDocumentSeries.GST_INVOICE);
        InvoiceJob ij = new InvoiceJob();
        ij.setJobUuid(j.getUuid());
        ij.setJobNo(j.getJobNo());
        ij.setJobName(j.getJobTitle());
        gst.addJob(ij);

        String gstDraftUuid = invoiceService.saveGeneratedInvoice(gst, "JOB_SPECIFIC", "DRAFT", null);
        assertEquals("DRAFT", invoiceService.getInvoiceByUuid(gstDraftUuid).getStatus());
        invoiceService.finalizeInvoice(gstDraftUuid);
        assertEquals("FINAL", invoiceService.getInvoiceByUuid(gstDraftUuid).getStatus());

        // REG-009: Void sets status='VOID', payment_status='VOID', is_void=1
        invoiceService.voidInvoice(gstDraftUuid, "QA Void Test");
        InvoiceMaster voided = invoiceService.getInvoiceByUuid(gstDraftUuid);
        assertEquals("VOID", voided.getStatus());
        assertEquals("VOID", voided.getPaymentStatus());
        assertTrue(voided.isVoid());
    }

    @Test
    @DisplayName("REG-010..013: Supplier authorization (ADMIN/non-ADMIN/missing session) & duplicate phone/mobile")
    void testReg010To013SupplierAuthAndDuplicate() {
        service.SupplierService supService = new service.SupplierService();
        model.Supplier s = new model.Supplier();
        s.setUuid(utils.ClientIdentifiers.newUuidV7String());
        s.setName("Auth Sup");
        s.setbusinessName("Auth Sup Co");
        s.setType("Paper");
        s.setPhone("9876543219");
        supService.addSupplier(s);

        // REG-013: Duplicate phone detected via duplicateMobileExists
        assertTrue(supService.duplicateMobileExists("9876543219", null));
        assertFalse(supService.duplicateMobileExists("9876543219", s.getUuid()));

        supService.deleteSupplier(s.getUuid());

        // REG-012: Missing session explicitly rejected
        utils.SessionManager.getInstance().logout();
        assertThrows(SecurityException.class, () -> supService.reviveSupplier(s.getUuid()));

        // REG-011: Non-admin explicitly rejected
        model.User nonAdmin = new model.User();
        nonAdmin.setUuid("user-1");
        nonAdmin.setUsername("operator");
        nonAdmin.setRole("USER");
        utils.SessionManager.getInstance().loginLocal(nonAdmin);
        assertThrows(SecurityException.class, () -> supService.reviveSupplier(s.getUuid()));

        // REG-010: Admin can revive supplier
        model.User admin = new model.User();
        admin.setUuid("admin-1");
        admin.setUsername("admin");
        admin.setRole("ADMIN");
        utils.SessionManager.getInstance().loginLocal(admin);
        try {
            supService.reviveSupplier(s.getUuid());
            assertTrue(supService.getAllSuppliers().stream().anyMatch(x -> s.getUuid().equals(x.getUuid())));
        } finally {
            utils.SessionManager.getInstance().logout();
        }
    }
}

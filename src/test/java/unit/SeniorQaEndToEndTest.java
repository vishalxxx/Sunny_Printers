package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import model.Binding;
import model.Client;
import model.Invoice;
import model.InvoiceJob;
import model.InvoiceMaster;
import model.Job;
import model.JobCard;
import model.JobCardSummary;
import model.JobItem;
import model.Paper;
import model.Printing;
import model.Supplier;
import repository.ClientRepository;
import repository.JobCardRepository;
import service.ClientService;
import service.InvoiceMasterService;
import service.JobCardPdfService;
import service.JobCardService;
import service.JobItemService;
import service.JobService;
import service.SupplierService;
import utils.ClientIdentifiers;
import utils.DBConnection;
import model.MasterDocumentSeries;
import utils.TestDatabaseHelper;

/**
 * Senior QA End-to-End Test Suite covering:
 * 1. Different Client types, validations, search, soft delete/revive
 * 2. Different Supplier types, validations, filtering, soft delete/revive
 * 3. Payments, partial payments, advances, refunds, deallocation
 * 4. Bill cancellation (Proforma cancel, Draft GST delete, Finalized GST void, Job cancellation reallocation)
 * 5. Job Card generation, finishing workflow, status sync, Hindi/English PDF & batch printing
 */
@Tag("unit")
public class SeniorQaEndToEndTest {

    private static String dbUrl;

    private final ClientRepository clientRepo = new ClientRepository();
    private final ClientService clientService = new ClientService();
    private final SupplierService supplierService = new SupplierService();
    private final JobService jobService = new JobService();
    private final JobItemService jobItemService = new JobItemService();
    private final JobCardService jobCardService = new JobCardService();
    private final JobCardPdfService jobCardPdfService = new JobCardPdfService();
    private final InvoiceMasterService invoiceService = new InvoiceMasterService();

    @BeforeAll
    public static void setup() throws Exception {
        dbUrl = TestDatabaseHelper.createIsolatedDb("SeniorQaEndToEndTest");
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

    @BeforeEach
    public void cleanTables() throws Exception {
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement()) {
            st.execute("PRAGMA foreign_keys = OFF;");
            for (String tbl : List.of(
                    "job_cards", "printing_items", "paper_items", "binding_items",
                    "ctp_items", "lamination_items", "job_items",
                    "invoice_job_mapping", "payment_allocations", "payments",
                    "job_cancellation_audit", "invoice_master", "jobs",
                    "suppliers", "clients")) {
                st.execute("DELETE FROM " + tbl + ";");
            }
            st.execute("PRAGMA foreign_keys = ON;");
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 1. CLIENTS QA SCENARIOS
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-01: Add different client types (B2B GST & B2C Unregistered), duplicate checks, search, soft delete & revive")
    public void testDifferentClientsLifecycle() throws Exception {
        // B2B Regular GST Client
        Client b2b = new Client(
                "Mahindra Infotech Solutions", "Vikram Mehta",
                "9811223344", "9811223345", "vikram@mahindra.in",
                "07AAACR5055K1Z9", "AAACR5055K",
                "Naraina Phase 1, Delhi", "Same", "Priority B2B client");
        b2b.setState("Delhi");
        b2b.setClientType("Regular");
        b2b.setCreditLimit(250000.0);
        b2b.setOpeningBalance(15000.0);
        assertTrue(clientRepo.save(b2b));

        // B2C Unregistered Individual Client
        Client b2c = new Client(
                "Raju Sweet House", "Raju Ji",
                "9899887766", "", "",
                "", "",
                "Karol Bagh, Delhi", "", "Cash on delivery");
        b2c.setState("Delhi");
        b2c.setClientType("Unregistered");
        assertTrue(clientRepo.save(b2c));

        List<Client> all = clientService.getAllClients();
        assertEquals(2, all.size());

        // Duplicate GSTIN & Mobile checks
        assertTrue(clientRepo.duplicateGstinExists("07AAACR5055K1Z9", null));
        assertFalse(clientRepo.duplicateGstinExists("07AAACR5055K1Z9", b2b.getClientUuid()));
        assertTrue(clientRepo.duplicateMobileExists("9899887766", null));
        assertFalse(clientRepo.duplicateMobileExists("9899887766", b2c.getClientUuid()));

        // Search
        List<Client> searchRes = clientService.searchClients("Mahindra");
        assertEquals(1, searchRes.size());
        assertEquals("Vikram Mehta", searchRes.get(0).getClientName());

        // Soft delete & revive
        assertTrue(clientRepo.deleteByUuid(b2c.getClientUuid()));
        assertEquals(1, clientService.getAllClients().size());
        assertTrue(clientRepo.reviveByUuid(b2c.getClientUuid()));
        assertEquals(2, clientService.getAllClients().size());
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 2. SUPPLIERS QA SCENARIOS
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-02: Add different supplier types (Paper, CTP, Binding, Lamination), duplicate checks, type filter, delete & revive")
    public void testDifferentSuppliersLifecycle() {
        Supplier paperSup = new Supplier();
        paperSup.setUuid(ClientIdentifiers.newUuidV7String());
        paperSup.setName("Suresh Bansal");
        paperSup.setbusinessName("Bansal Paper Mart");
        paperSup.setPhone("9810011223");
        paperSup.setGstNumber("07AABCB1234F1Z2");
        paperSup.setType("Paper");
        supplierService.addSupplier(paperSup);

        Supplier ctpSup = new Supplier();
        ctpSup.setUuid(ClientIdentifiers.newUuidV7String());
        ctpSup.setName("Amit Sharma");
        ctpSup.setbusinessName("Sharp CTP Plates");
        ctpSup.setPhone("9810044556");
        ctpSup.setMobile("9810044556");
        ctpSup.setType("CTP");
        supplierService.addSupplier(ctpSup);

        Supplier bindSup = new Supplier();
        bindSup.setUuid(ClientIdentifiers.newUuidV7String());
        bindSup.setName("Ramesh Verma");
        bindSup.setbusinessName("Verma Book Binding");
        bindSup.setPhone("9810077889");
        bindSup.setType("Binding");
        supplierService.addSupplier(bindSup);

        assertEquals(3, supplierService.getAllSuppliers().size());
        assertEquals(1, supplierService.getSuppliersByType("Paper").size());
        assertEquals(1, supplierService.getSuppliersByType("CTP").size());
        assertEquals(1, supplierService.getSuppliersByType("Binding").size());

        // Duplicate checks
        assertTrue(supplierService.duplicateGstinExists("07AABCB1234F1Z2", null));
        assertTrue(supplierService.duplicateMobileExists("9810044556", null));
        assertFalse(supplierService.duplicateMobileExists("9810044556", ctpSup.getUuid()));

        // Update supplier (reload so auto-generated supplier_code is present)
        Supplier ctpReloaded = supplierService.getSuppliersByType("CTP").get(0);
        ctpReloaded.setbusinessName("Sharp Digital CTP");
        supplierService.updateSupplier(ctpReloaded);
        assertTrue(supplierService.getSuppliersByType("CTP").get(0).getbusinessName().contains("Sharp Digital"));

        // Soft delete & revive (requires ADMIN session)
        supplierService.deleteSupplier(bindSup.getUuid());
        assertEquals(2, supplierService.getAllSuppliers().size());
        model.User admin = new model.User();
        admin.setUuid("qa-admin-uuid");
        admin.setUsername("qa_admin");
        admin.setRole("ADMIN");
        utils.SessionManager.getInstance().loginLocal(admin);
        try {
            supplierService.reviveSupplier(bindSup.getUuid());
            assertEquals(3, supplierService.getAllSuppliers().size());
        } finally {
            utils.SessionManager.getInstance().logout();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 3. PAYMENTS & REFUNDS QA SCENARIOS
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-03: Payments (Partial, Full -> PAID) and Refunds (Advance refund & payment deallocation)")
    public void testPaymentsAndRefunds() throws Exception {
        Client client = createTestClient("Payment QA Client", "9911002233");
        Job job = createCompletedJobWithAmount(client.getClientUuid(), "Booklet Printing", 10000.0);

        Invoice inv = buildInvoice(client, job, 10000.0, MasterDocumentSeries.PROFORMA_INVOICE);
        String invUuid = invoiceService.saveGeneratedInvoice(inv, "JOB_SPECIFIC", "ISSUED", null);
        assertNotNull(invUuid);

        // Partial payment (4000 of 10000)
        invoiceService.registerPayment(invUuid, 4000.0, 10000.0);
        InvoiceMaster afterPartial = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals("PARTIAL_PAID", afterPartial.getPaymentStatus());
        assertEquals(4000.0, afterPartial.getPaidAmount(), 0.01);

        // Remaining payment (6000 -> total 10000 -> PAID)
        invoiceService.registerPayment(invUuid, 6000.0, 10000.0);
        InvoiceMaster afterFull = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals("PAID", afterFull.getPaymentStatus());
        assertEquals(10000.0, afterFull.getPaidAmount(), 0.01);

        // Refund advance on invoice (e.g. 2500)
        invoiceService.refundAdvanceForInvoice(invUuid, client.getClientUuid(), 2500.0);
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT COUNT(*), COALESCE(SUM(ABS(amount)), 0) FROM payments WHERE client_uuid = ? AND UPPER(type) = 'REFUND'")) {
            ps.setString(1, client.getClientUuid());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "Refund payment record should be created");
                assertEquals(2500.0, rs.getDouble(2), 0.01);
            }
        }

        // Deallocate payments
        invoiceService.deallocatePaymentsForInvoice(invUuid);
        InvoiceMaster afterDealloc = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(0.0, afterDealloc.getPaidAmount(), 0.01);
        assertEquals("KEPT_AS_ADVANCE", afterDealloc.getPaymentStatus());
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 4. BILL CANCELLATION QA SCENARIOS
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-04: Bill Cancellation (Proforma cancel, Draft GST delete, Finalized GST void, Job cancellation audit)")
    public void testBillCancellationScenarios() throws Exception {
        Client client = createTestClient("Cancel QA Client", "9922003344");

        // Scenario A: Cancel Proforma Invoice WITHOUT cancelling linked job (job returns to Completed)
        Job jobA = createCompletedJobWithAmount(client.getClientUuid(), "Flyers Batch A", 5000.0);
        Invoice piA = buildInvoice(client, jobA, 5000.0, MasterDocumentSeries.PROFORMA_INVOICE);
        String piAUuid = invoiceService.saveGeneratedInvoice(piA, "JOB_SPECIFIC", "ISSUED", null);
        invoiceService.cancelProformaInvoice(piAUuid, false);

        InvoiceMaster piAAfter = invoiceService.getInvoiceByUuid(piAUuid);
        assertEquals("CANCELLED", piAAfter.getStatus());
        Job jobAAfter = jobService.getJobByUuid(jobA.getUuid());
        assertEquals("Completed", jobAAfter.getStatus());

        // Scenario B: Cancel Proforma Invoice WITH cancelling linked job
        Job jobB = createCompletedJobWithAmount(client.getClientUuid(), "Flyers Batch B", 3000.0);
        Invoice piB = buildInvoice(client, jobB, 3000.0, MasterDocumentSeries.PROFORMA_INVOICE);
        String piBUuid = invoiceService.saveGeneratedInvoice(piB, "JOB_SPECIFIC", "ISSUED", null);
        invoiceService.cancelProformaInvoice(piBUuid, true);

        assertEquals("CANCELLED", invoiceService.getInvoiceByUuid(piBUuid).getStatus());
        assertEquals("Cancelled", jobService.getJobByUuid(jobB.getUuid()).getStatus());

        // Scenario C: Delete Draft GST Invoice
        Job jobC = createCompletedJobWithAmount(client.getClientUuid(), "Brochure Draft", 8000.0);
        Invoice gstDraft = buildInvoice(client, jobC, 8000.0, MasterDocumentSeries.GST_INVOICE);
        String gstDraftUuid = invoiceService.saveGeneratedInvoice(gstDraft, "JOB_SPECIFIC", "DRAFT", null);
        invoiceService.deleteDraftGstInvoice(gstDraftUuid, false);

        Job jobCAfter = jobService.getJobByUuid(jobC.getUuid());
        assertEquals("Completed", jobCAfter.getStatus(), "Job should revert to Completed after draft GST deletion");

        // Scenario D: Finalize GST Invoice & Void it
        Job jobD = createCompletedJobWithAmount(client.getClientUuid(), "Catalog Final", 12000.0);
        Invoice gstFinal = buildInvoice(client, jobD, 12000.0, MasterDocumentSeries.GST_INVOICE);
        String gstFinalUuid = invoiceService.saveGeneratedInvoice(gstFinal, "JOB_SPECIFIC", "DRAFT", null);
        String finalNo = invoiceService.finalizeInvoice(gstFinalUuid);
        assertNotNull(finalNo);
        assertEquals("FINAL", invoiceService.getInvoiceByUuid(gstFinalUuid).getStatus());

        invoiceService.voidInvoice(gstFinalUuid, "Wrong GSTIN entered");
        assertEquals("VOID", invoiceService.getInvoiceByUuid(gstFinalUuid).getStatus());
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 5. JOB CARD GENERATION, WORKFLOW, STATUS SYNC & BATCH PDF QA SCENARIOS
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-05: Job Card generation, pre-population, finishing workflow, status sync, Hindi/English PDF & batch print")
    public void testJobCardGenerationWorkflowAndBatchPdf() throws Exception {
        Client client = createTestClient("Doraemon Stickers Co", "9933004455");

        // Create Job with assigned client (avoiding createDraftJob FK bug so Job Card flow is tested)
        Job job = createJobWithClient(client.getClientUuid(), "Doraemon GolaStick", "In Progress");

        Printing p = new Printing();
        p.setQty(10000);
        p.setUnits("15x20");
        p.setColor("4/C");
        p.setSide("S/S");
        p.setSets("1 Set");
        p.setAmount(12000.0);
        jobItemService.addJobItem(job.getUuid(), p);

        Paper paper = new Paper();
        paper.setQty(50);
        paper.setUnits("PKT");
        paper.setSize("20x30");
        paper.setGsm("170");
        paper.setType("Gumming");
        paper.setAmount(8000.0);
        jobItemService.addJobItem(job.getUuid(), paper);

        Binding binding = new Binding();
        binding.setProcess("Folding + Pin");
        binding.setQty(10000);
        binding.setAmount(1500.0);
        jobItemService.addJobItem(job.getUuid(), binding);

        Job reloadedJob = jobService.getJobByUuid(job.getUuid());
        List<JobItem> items = jobItemService.getJobItems(job.getUuid());
        assertEquals(3, items.size());

        // Generate Job Card
        JobCard card = jobCardService.generateOrGet(reloadedJob, items);
        assertNotNull(card);
        assertEquals(reloadedJob.getJobCode(), card.getJobCardNumber());
        assertEquals("1 Set", card.getPrintingSet());
        assertEquals("4/C", card.getSetColour());
        assertEquals("S/S", card.getPrintingType());

        // Update production & finishing workflow
        card.setCtpPlates("4 Plate + Backing");
        card.setMachineName("Heidelberg");
        card.setMachineSize("20x30");
        card.setBindingStatus("COMPLETED");
        card.setFoldingStatus("IN_PROGRESS");
        card.setFinalCounter(10150);
        card.setActualPrintedQty(10000);
        card.setWastageQty(150);
        card.setOperatorName("Suresh");
        card.setPreparedBy("Admin");
        assertTrue(jobCardService.save(card));

        // Verify Job Card listing status matches parent Job status
        List<JobCardSummary> listed = jobCardService.getAllJobCards();
        assertEquals(1, listed.size());
        assertEquals("In Progress", listed.get(0).getJobStatus());
        assertEquals("Doraemon Stickers Co", listed.get(0).getClientBusinessName());

        // Update Job status to Completed -> Job Card listing status must automatically become Completed
        jobService.updateJobStatus(job.getUuid(), "Completed");
        assertEquals("Completed", jobCardService.getAllJobCards().get(0).getJobStatus());

        // Generate Hindi, English, and Batch PDFs
        File hiPdf = jobCardPdfService.generate(reloadedJob, card, items, client.getBusinessName(), null, true);
        File enPdf = jobCardPdfService.generate(reloadedJob, card, items, client.getBusinessName(), null, false);
        File batchPdf = jobCardPdfService.generateBatch(
                List.of(new JobCardPdfService.BatchEntry(reloadedJob, card, items, client.getBusinessName())),
                null, true);

        assertTrue(hiPdf.exists() && hiPdf.length() > 1000);
        assertTrue(enPdf.exists() && enPdf.length() > 1000);
        assertTrue(batchPdf.exists() && batchPdf.length() > 1000);

        hiPdf.delete();
        enPdf.delete();
        batchPdf.delete();
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 6. DRAFT JOB CREATION (NEGATIVE / BUG-EXPOSING QA SCENARIO)
    // ═══════════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("QA-06: Reject Job Creation without Client or Job Name (Mandatory Rules 1-4)")
    public void testCreateDraftJobWithoutClient() {
        assertThrows(IllegalArgumentException.class,
                () -> jobService.createJob("", "Some Title", LocalDate.now()),
                "Job creation without client must be rejected");
        assertThrows(IllegalArgumentException.class,
                () -> jobService.createJob("non-existent-client", "   ", LocalDate.now()),
                "Job creation without job title must be rejected");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Client createTestClient(String businessName, String mobile) throws Exception {
        Client c = new Client(businessName, businessName + " Contact", mobile, "", "", "", "", "Delhi", "", "");
        assertTrue(clientRepo.save(c));
        return c;
    }

    private Job createJobWithClient(String clientUuid, String title, String status) throws Exception {
        Job job = new Job();
        job.setUuid(UUID.randomUUID().toString());
        job.setClientUuid(clientUuid);
        job.setJobCode("JOB-" + System.nanoTime() % 100000);
        job.setJobTitle(title);
        job.setJobDate(LocalDate.now());
        job.setStatus(status);
        try (Connection con = DBConnection.getConnection()) {
            new repository.JobRepository().insertJob(con, job);
        }
        return jobService.getJobByUuid(job.getUuid());
    }

    private Job createCompletedJobWithAmount(String clientUuid, String title, double amount) throws Exception {
        Job job = createJobWithClient(clientUuid, title, "Completed");

        Printing p = new Printing();
        p.setQty(1000);
        p.setUnits("12x18");
        p.setColor("4/C");
        p.setSide("S/S");
        p.setAmount(amount);
        jobItemService.addJobItem(job.getUuid(), p);
        return jobService.getJobByUuid(job.getUuid());
    }

    private Invoice buildInvoice(Client client, Job job, double total, MasterDocumentSeries series) {
        Invoice inv = new Invoice();
        inv.setClientId(client.getClientUuid());
        inv.setClientName(client.getBusinessName());
        inv.setInvoiceDate(LocalDate.now());
        inv.setGrandTotal(total);
        inv.setTotalAfterTax(total);
        inv.setRoundOff(0.0);
        inv.setMasterDocumentSeries(series);

        InvoiceJob ij = new InvoiceJob();
        ij.setJobUuid(job.getUuid());
        ij.setJobNo(job.getJobNo());
        ij.setJobName(job.getJobTitle());
        inv.addJob(ij);
        return inv;
    }
}

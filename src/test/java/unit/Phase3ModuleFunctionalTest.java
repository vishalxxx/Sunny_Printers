package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import model.BankDetails;
import model.Binding;
import model.Client;
import model.CompanyDetails;
import model.CtpPlate;
import model.Invoice;
import model.InvoiceJob;
import model.InvoiceMaster;
import model.Job;
import model.Lamination;
import model.MasterDocumentSeries;
import model.Paper;
import model.Printing;
import model.Supplier;
import model.TaxMasterItem;
import model.User;
import repository.ClientRepository;
import repository.JobCardRepository;
import repository.JobRepository;
import repository.UserRepository;
import service.AuthService;
import service.BankDetailsService;
import service.CompanyDetailsService;
import service.InvoiceMasterService;
import service.JobItemService;
import service.JobService;
import service.SupplierService;
import service.TaxMasterService;
import utils.ClientIdentifiers;
import utils.DBConnection;
import utils.SessionManager;
import utils.TestDatabaseHelper;

/**
 * Phase 3 Module-Wise Functional Test Suite (isolated SQLite test DB).
 * Establishes the baseline functional behavior across all modules without modifying application code.
 */
@Tag("unit")
public class Phase3ModuleFunctionalTest {

    private static String dbUrl;

    private final AuthService authService = new AuthService();
    private final UserRepository userRepo = new UserRepository();
    private final ClientRepository clientRepo = new ClientRepository();
    private final SupplierService supplierService = new SupplierService();
    private final JobService jobService = new JobService();
    private final JobRepository jobRepo = new JobRepository();
    private final JobItemService jobItemService = new JobItemService();
    private final InvoiceMasterService invoiceService = new InvoiceMasterService();
    private final TaxMasterService taxService = new TaxMasterService();
    private final CompanyDetailsService companyService = new CompanyDetailsService();
    private final BankDetailsService bankService = new BankDetailsService();

    @BeforeAll
    static void setup() throws Exception {
        dbUrl = TestDatabaseHelper.createIsolatedDb("Phase3ModuleFunctionalTest");
        DBConnection.setTestDatabaseUrl(dbUrl);
        try (Connection con = DBConnection.getConnection()) {
            JobCardRepository.ensureSchema(con);
        }
    }

    @AfterAll
    static void tearDown() {
        SessionManager.getInstance().logout();
        DBConnection.clearTestDatabaseUrl();
    }

    private Client createTestClient(String name, String gstin, String phone) throws Exception {
        Client c = new Client(
                name + " Pvt Ltd", name,
                phone, "", "",
                gstin != null ? gstin : "", "",
                "Mumbai", "", "");
        c.setState("Maharashtra");
        c.setClientType(gstin != null && !gstin.isBlank() ? "Regular" : "Unregistered");
        assertTrue(clientRepo.save(c));
        return c;
    }

    private Job createTestJob(String clientUuid, String title, String status) throws Exception {
        Job j = new Job();
        j.setUuid(UUID.randomUUID().toString());
        j.setClientUuid(clientUuid);
        j.setJobCode("SP/JOB/26-27/" + UUID.randomUUID().toString().substring(0, 8));
        j.setJobTitle(title);
        j.setJobDate(LocalDate.now());
        j.setStatus(status);
        try (Connection con = DBConnection.getConnection()) {
            jobRepo.insertJob(con, j);
        }
        return jobService.getJobByUuid(j.getUuid());
    }

    @Test
    @DisplayName("TC-AUTH-001..003: Local authentication positive, empty, and wrong password")
    void testAuthenticationModule() throws Exception {
        User u = new User();
        u.setUuid(ClientIdentifiers.newUuidV7String());
        u.setUsername("qa_admin_" + System.nanoTime());
        u.setPassword("Pass@123");
        u.setRole("ADMIN");
        userRepo.create(u);

        AuthService.LoginResult emptyUser = authService.signIn("", "Pass@123");
        assertFalse(emptyUser.isSuccess());
        assertEquals(AuthService.AuthOutcome.INVALID_CREDENTIALS, emptyUser.outcome());

        AuthService.LoginResult emptyPass = authService.signIn(u.getUsername(), "");
        assertFalse(emptyPass.isSuccess());
        assertEquals(AuthService.AuthOutcome.INVALID_CREDENTIALS, emptyPass.outcome());

        AuthService.LoginResult wrongPass = authService.signIn(u.getUsername(), "WrongPass");
        assertFalse(wrongPass.isSuccess());
        assertEquals(AuthService.AuthOutcome.INVALID_CREDENTIALS, wrongPass.outcome());

        AuthService.LoginResult ok = authService.signIn(u.getUsername(), "Pass@123");
        assertTrue(ok.isSuccess(), "Valid local login should succeed");
        assertNotNull(SessionManager.getInstance().getCurrentUser());
    }

    @Test
    @DisplayName("TC-CLI-001..005: Clients CRUD, duplicate checks, soft delete & revive")
    void testClientsModule() throws Exception {
        SessionManager.getInstance().logout(); // ensure non-admin active-list filtering applies
        String gstin = "27AABCU9603R1ZM";
        String phone = "9876500111";
        Client b2b = createTestClient("Alpha Print", gstin, phone);
        Client b2c = createTestClient("Beta Walkin", "", "9876500222");

        assertNotNull(clientRepo.findByUuid(b2b.getClientUuid()));
        assertNotNull(clientRepo.findByUuid(b2c.getClientUuid()));

        assertTrue(clientRepo.duplicateGstinExists(gstin, null));
        assertFalse(clientRepo.duplicateGstinExists(gstin, b2b.getClientUuid()));
        assertTrue(clientRepo.duplicateMobileExists(phone, null));
        assertFalse(clientRepo.duplicateMobileExists(phone, b2b.getClientUuid()));

        assertTrue(clientRepo.deleteByUuid(b2c.getClientUuid()));
        assertTrue(clientRepo.findAllSortedById().stream().noneMatch(c -> b2c.getClientUuid().equals(c.getClientUuid())));

        assertTrue(clientRepo.reviveByUuid(b2c.getClientUuid()));
        assertTrue(clientRepo.findAllSortedById().stream().anyMatch(c -> b2c.getClientUuid().equals(c.getClientUuid())));
    }

    @Test
    @DisplayName("TC-SUP-002..003: Suppliers duplicate mobile/phone and non-ADMIN revive")
    void testSuppliersDuplicateAndAuth() {
        SessionManager.getInstance().logout();
        Supplier s = new Supplier();
        s.setUuid(ClientIdentifiers.newUuidV7String());
        s.setName("Paper House " + System.nanoTime());
        s.setbusinessName("Paper House Pvt Ltd");
        s.setType("Paper");
        s.setPhone("9811122233");
        s.setGstNumber("27AAACR5055K1Z7");
        supplierService.addSupplier(s);

        assertTrue(supplierService.duplicateGstinExists("27AAACR5055K1Z7", null));
        assertTrue(supplierService.duplicateMobileExists("9811122233", null),
                "BUG-006: duplicateMobileExists should detect duplicate phone numbers");
    }

    @Test
    @DisplayName("TC-JOB-003..004: Mandatory Rules 1, 2, 4 - insertJob rejects blank client or title")
    void testInsertJobValidation() throws Exception {
        Client c = createTestClient("Job Client", "", "9800011122");

        Job missingClient = new Job();
        missingClient.setUuid(ClientIdentifiers.newUuidV7String());
        missingClient.setClientUuid("");
        missingClient.setJobTitle("Valid Title");
        missingClient.setStatus("Created");
        try (Connection con = DBConnection.getConnection()) {
            assertThrows(IllegalArgumentException.class, () -> jobRepo.insertJob(con, missingClient),
                    "BUG-002: Blank clientUuid must throw IllegalArgumentException");
        }

        Job missingTitle = new Job();
        missingTitle.setUuid(ClientIdentifiers.newUuidV7String());
        missingTitle.setClientUuid(c.getClientUuid());
        missingTitle.setJobTitle("   ");
        missingTitle.setStatus("Created");
        try (Connection con = DBConnection.getConnection()) {
            assertThrows(IllegalArgumentException.class, () -> jobRepo.insertJob(con, missingTitle),
                    "BUG-002: Blank jobTitle must throw IllegalArgumentException");
        }
    }

    @Test
    @DisplayName("TC-JOB-005..006: Mandatory Rule 3 - updateJobStatus requires valid client & title")
    void testJobStatusTransitionAndDetailsValidation() throws Exception {
        Client c = createTestClient("Status Client", "", "9800033344");
        Job j = createTestJob(c.getClientUuid(), "Valid Job", "DRAFT");

        assertThrows(IllegalArgumentException.class, () -> jobService.updateJobDetails(j.getUuid(), "   ", LocalDate.now()));

        try (Connection con = DBConnection.getConnection();
                PreparedStatement ps = con.prepareStatement("UPDATE jobs SET job_title = '' WHERE uuid = ?")) {
            ps.setString(1, j.getUuid());
            ps.executeUpdate();
        }
        assertThrows(IllegalStateException.class, () -> jobService.updateJobStatus(j.getUuid(), "In Progress"),
                "BUG-003: Transitioning incomplete job must be rejected");
    }

    @Test
    @DisplayName("TC-JOB-008: Costing items CRUD (Paper, Binding, Lamination, CTP, Printing)")
    void testCostingItemsCrud() throws Exception {
        Client c = createTestClient("Costing Client", "", "9800055566");
        Job j = createTestJob(c.getClientUuid(), "Catalog", "Created");

        Paper paper = new Paper();
        paper.setType("Art Paper 130gsm");
        paper.setSize("23x36");
        paper.setQty(500);
        paper.setUnits("Sheets");
        paper.setAmount(5000.0);
        jobItemService.addJobItem(j.getUuid(), paper);

        Binding binding = new Binding();
        binding.setProcess("Center Pinning");
        binding.setQty(500);
        binding.setUnits("Books");
        binding.setRate(2.0);
        binding.setAmount(1000.0);
        jobItemService.addJobItem(j.getUuid(), binding);

        CtpPlate ctp = new CtpPlate();
        ctp.setPlateSize("23x36");
        ctp.setQty(4);
        ctp.setBacking("Yes");
        ctp.setAmount(1200.0);
        jobItemService.addJobItem(j.getUuid(), ctp);

        Lamination lam = new Lamination();
        lam.setType("Matt");
        lam.setSize("23x36");
        lam.setSide("Single");
        lam.setQty(500);
        lam.setUnit("Sheets");
        lam.setAmount(800.0);
        jobItemService.addJobItem(j.getUuid(), lam);

        // Printing item (checks BUG-007: printing_items.size)
        Printing printing = new Printing();
        printing.setSize("23x36");
        printing.setQty(500);
        printing.setUnits("Sheets");
        printing.setColor("4/C");
        printing.setSide("S/S");
        printing.setAmount(2000.0);
        jobItemService.addJobItem(j.getUuid(), printing);

        assertEquals(10000.0, jobService.getSumJobItemsAmountForJobUuids(List.of(j.getUuid())), 0.01);
    }

    @Test
    @DisplayName("TC-PAY-001 & TC-INV-003: Partial payment accumulation (BUG-004) & Void status (BUG-005)")
    void testPaymentAccumulationAndVoidStatus() throws Exception {
        Client c = createTestClient("Finance Client", "27AABCU9603R1ZN", "9800077788");
        Job j = createTestJob(c.getClientUuid(), "Invoice Job", "Completed");

        Paper paper = new Paper();
        paper.setType("Maplitho");
        paper.setQty(100);
        paper.setUnits("Sheets");
        paper.setAmount(1000.0);
        jobItemService.addJobItem(j.getUuid(), paper);

        Invoice inv = new Invoice();
        inv.setInvoiceDate(LocalDate.now());
        inv.setClientId(c.getClientUuid());
        inv.setClientName(c.getBusinessName());
        inv.setGrandTotal(1000.0);
        inv.setTotalAfterTax(1000.0);
        inv.setRoundOff(0.0);
        inv.setMasterDocumentSeries(MasterDocumentSeries.GST_INVOICE);
        InvoiceJob ij = new InvoiceJob();
        ij.setJobUuid(j.getUuid());
        ij.setJobNo(j.getJobNo());
        ij.setJobName(j.getJobTitle());
        inv.addJob(ij);

        String invUuid = invoiceService.saveGeneratedInvoice(inv, "JOB_SPECIFIC", "DRAFT", null);
        invoiceService.finalizeInvoice(invUuid);

        // Partial payment 1: 400
        invoiceService.registerPayment(invUuid, 400.0, 1000.0);
        // Partial payment 2: 600
        invoiceService.registerPayment(invUuid, 600.0, 1000.0);

        InvoiceMaster afterPay = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(1000.0, afterPay.getPaidAmount(), 0.01, "BUG-004: paid_amount should accumulate to 1000.0");
        assertEquals("PAID", afterPay.getPaymentStatus(), "BUG-004: payment_status should be PAID");

        // Void invoice check (BUG-005)
        invoiceService.voidInvoice(invUuid, "QA void test");
        InvoiceMaster afterVoid = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals("VOID", afterVoid.getStatus(), "BUG-005: status column must become VOID");
    }

    @Test
    @DisplayName("TC-SET-001..002: Tax Master, Company Details, Bank Details CRUD")
    void testSettingsAndMasters() {
        TaxMasterItem tax = new TaxMasterItem();
        tax.setItemName("Printed Books QA");
        tax.setItemType("GOODS");
        tax.setHsnSac("4901");
        tax.setCodeType("HSN");
        tax.setDescription("Brochures and Leaflets");
        tax.setGstRate(12.0);
        tax.setActive(true);
        TaxMasterItem savedTax = taxService.save(tax);
        assertNotNull(savedTax.getUuid());
        assertTrue(taxService.countFiltered("4901", null, null, 1) >= 1);

        CompanyDetails comp = new CompanyDetails();
        comp.setTradeName("Sunny Printers QA");
        comp.setGstin("27AABCU9603R1ZP");
        comp.setState("Maharashtra");
        comp.setActive(true);
        CompanyDetails savedComp = companyService.save(comp);
        assertNotNull(savedComp.getUuid());

        BankDetails bank = new BankDetails();
        bank.setBankName("HDFC Bank");
        bank.setAccountHolderName("Sunny Printers");
        bank.setAccountNo("123456789012");
        bank.setIfscCode("HDFC0000001");
        bank.setActive(true);
        BankDetails savedBank = bankService.save(bank);
        assertNotNull(savedBank.getUuid());
    }

    @Test
    @DisplayName("TC-SYNC-003: Parallel SQLite writes through WriteCoordinatedConnection")
    void testConcurrentWrites() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger failures = new AtomicInteger(0);
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    DBConnection.setTestDatabaseUrl(dbUrl);
                    createTestClient("Concurrent Client " + idx, "", "98123456" + String.format("%02d", idx));
                } catch (Throwable t) {
                    failures.incrementAndGet();
                } finally {
                    DBConnection.clearTestDatabaseUrl();
                    latch.countDown();
                }
            });
        }
        latch.await();
        pool.shutdown();
        assertEquals(0, failures.get(), "All parallel SQLite writes should succeed via SQLiteWriteCoordinator");
    }
}

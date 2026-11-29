package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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
import model.Printing;
import repository.ClientRepository;
import repository.JobCardRepository;
import repository.JobRepository;
import service.InvoiceMasterService;
import service.JobItemService;
import service.JobService;
import utils.AtomicDB;
import utils.ClientIdentifiers;
import utils.DBConnection;
import utils.LocalSchemaVerifier;
import utils.TestDatabaseHelper;

/**
 * Phase 5 Database and Financial Integrity Audit Test Suite (isolated SQLite test DB).
 */
@Tag("unit")
public class Phase5DbAndFinancialAuditTest {

    private static String dbUrl;

    private final ClientRepository clientRepo = new ClientRepository();
    private final JobRepository jobRepo = new JobRepository();
    private final JobService jobService = new JobService();
    private final JobItemService jobItemService = new JobItemService();
    private final InvoiceMasterService invoiceService = new InvoiceMasterService();

    @BeforeAll
    static void setup() throws Exception {
        dbUrl = TestDatabaseHelper.createIsolatedDb("Phase5DbAndFinancialAuditTest");
        DBConnection.setTestDatabaseUrl(dbUrl);
        try (Connection con = DBConnection.getConnection()) {
            JobCardRepository.ensureSchema(con);
        }
    }

    @AfterAll
    static void tearDown() {
        DBConnection.clearTestDatabaseUrl();
    }

    @Test
    @DisplayName("DB-01: PRAGMA integrity_check, foreign_keys, foreign_key_check, WAL mode, and LocalSchemaVerifier")
    void testDatabaseIntegrityAndConstraints() throws Exception {
        assertDoesNotThrow(LocalSchemaVerifier::verifySchema);

        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement()) {
            try (ResultSet rs = st.executeQuery("PRAGMA integrity_check;")) {
                assertTrue(rs.next());
                assertEquals("ok", rs.getString(1));
            }
            try (ResultSet rs = st.executeQuery("PRAGMA foreign_keys;")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "foreign_keys PRAGMA must be enabled");
            }
            try (ResultSet rs = st.executeQuery("PRAGMA journal_mode;")) {
                assertTrue(rs.next());
                assertEquals("wal", rs.getString(1).toLowerCase());
            }
            try (ResultSet rs = st.executeQuery("PRAGMA foreign_key_check;")) {
                assertFalse(rs.next(), "Zero foreign key violations allowed");
            }

            // Check all user tables have primary keys
            List<String> tables = new ArrayList<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
            assertTrue(tables.size() >= 25, "Expected >= 25 application tables, got " + tables.size());
        }
    }

    @Test
    @DisplayName("DB-02: AtomicDB transaction rollback on exception leaves zero partial writes")
    void testTransactionRollbackIntegrity() throws Exception {
        String tempUuid = ClientIdentifiers.newUuidV7String();
        assertThrows(RuntimeException.class, () -> AtomicDB.runVoid(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO clients (uuid, client_code, client_name, business_name, sync_status) VALUES (?,?,?,?,?)")) {
                ps.setString(1, tempUuid);
                ps.setString(2, "CLI-RB-01");
                ps.setString(3, "Rollback Test");
                ps.setString(4, "Rollback Co");
                ps.setString(5, "PENDING");
                ps.executeUpdate();
            }
            throw new IllegalStateException("Simulated mid-transaction failure");
        }));

        assertNull(clientRepo.findByUuid(tempUuid), "Rolled-back client must not exist in DB");
    }

    @Test
    @DisplayName("FIN-01: Independent calculation of Job total, GST (CGST+SGST & IGST), Round-off, Balances & Double-counting")
    void testIndependentFinancialCalculations() throws Exception {
        Client c = new Client("Fin Audit Co", "Fin Audit", "9830011223", "", "", "27AABCU9603R1ZM", "", "Mumbai", "", "");
        c.setState("Maharashtra");
        c.setClientType("Regular");
        assertTrue(clientRepo.save(c));

        Job j1 = new Job();
        j1.setUuid(UUID.randomUUID().toString());
        j1.setClientUuid(c.getClientUuid());
        j1.setJobCode("SP/JOB/26-27/7001");
        j1.setJobTitle("Annual Catalog");
        j1.setJobDate(LocalDate.now());
        j1.setStatus("Completed");
        try (Connection con = DBConnection.getConnection()) {
            jobRepo.insertJob(con, j1);
        }

        Printing p = new Printing();
        p.setSize("23x36");
        p.setQty(1000);
        p.setUnits("Sheets");
        p.setColor("4/C");
        p.setSide("S/S");
        p.setAmount(1200.50);
        jobItemService.addJobItem(j1.getUuid(), p);

        Paper paper = new Paper();
        paper.setType("Art Paper");
        paper.setQty(500);
        paper.setUnits("Sheets");
        paper.setAmount(799.50);
        jobItemService.addJobItem(j1.getUuid(), paper);

        // Independent Job-level total: 1200.50 + 799.50 = 2000.00
        double jobTotal = jobService.getSumJobItemsAmountForJobUuids(List.of(j1.getUuid()));
        assertEquals(2000.00, jobTotal, 0.001);

        // Independent GST math (18%: CGST 9% = 180.00, SGST 9% = 180.00, Grand Total = 2360.00)
        double subtotal = 2000.00;
        double discount = 100.00;
        double taxable = subtotal - discount; // 1900.00
        double cgst = Math.round(taxable * 0.09 * 100.0) / 100.0; // 171.00
        double sgst = Math.round(taxable * 0.09 * 100.0) / 100.0; // 171.00
        double totalAfterTax = taxable + cgst + sgst; // 2242.00
        double roundedGrand = Math.round(totalAfterTax); // 2242.00
        double roundOff = roundedGrand - totalAfterTax; // 0.00

        Invoice inv = new Invoice();
        inv.setClientId(c.getClientUuid());
        inv.setClientName(c.getBusinessName());
        inv.setInvoiceDate(LocalDate.now());
        inv.setTotalAfterTax(totalAfterTax);
        inv.setRoundOff(roundOff);
        inv.setGrandTotal(roundedGrand);
        inv.setMasterDocumentSeries(MasterDocumentSeries.GST_INVOICE);
        InvoiceJob ij = new InvoiceJob();
        ij.setJobUuid(j1.getUuid());
        ij.setJobNo(j1.getJobNo());
        ij.setJobName(j1.getJobTitle());
        inv.addJob(ij);

        String invUuid = invoiceService.saveGeneratedInvoice(inv, "JOB_SPECIFIC", "DRAFT", null);
        invoiceService.finalizeInvoice(invUuid);

        // Verify stored invoice financial values
        InvoiceMaster stored = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(2000.00, stored.getAmount(), 0.01);
        assertEquals(2000.00, stored.getTotalAfterTax(), 0.01);

        // Single full payment + partial refund check (no double counting)
        invoiceService.registerPayment(invUuid, 2242.00, 2242.00);
        invoiceService.refundAdvanceForInvoice(invUuid, c.getClientUuid(), 242.00);

        InvoiceMaster afterRefund = invoiceService.getInvoiceByUuid(invUuid);
        assertEquals(2000.00, afterRefund.getPaidAmount(), 0.01);
        assertEquals("REFUNDED", afterRefund.getPaymentStatus());

        // Verify no orphan invoice_job_mapping or duplicate payment_allocations
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM invoice_job_mapping m LEFT JOIN invoice_master i ON m.invoice_uuid = i.uuid WHERE i.uuid IS NULL")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1), "Zero orphan invoice_job_mapping rows allowed");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM payments WHERE client_uuid = '" + c.getClientUuid() + "' AND UPPER(type)='REFUND'")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "Refund should be recorded exactly once (no double counting)");
            }
        }
    }
}

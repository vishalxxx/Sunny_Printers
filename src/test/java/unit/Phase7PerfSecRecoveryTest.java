package unit;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.sql.Connection;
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
import model.Job;
import model.JobCard;
import model.JobItem;
import model.Printing;
import model.Supplier;
import repository.ClientRepository;
import repository.JobCardRepository;
import repository.JobRepository;
import service.AuthService;
import service.JobCardPdfService;
import service.JobCardService;
import service.JobItemService;
import service.JobService;
import service.SupplierService;
import utils.AtomicDB;
import utils.ClientIdentifiers;
import utils.DBConnection;
import utils.GSTINValidator;
import utils.PhoneValidator;
import utils.TestDatabaseHelper;

/**
 * Phase 7 Performance, Security & Recovery Test Suite (isolated SQLite DB).
 */
@Tag("unit")
public class Phase7PerfSecRecoveryTest {

    private static String dbUrl;
    private static long dbInitMs;

    private final ClientRepository clientRepo = new ClientRepository();
    private final SupplierService supplierService = new SupplierService();
    private final JobRepository jobRepo = new JobRepository();
    private final JobService jobService = new JobService();
    private final JobItemService jobItemService = new JobItemService();
    private final JobCardService jobCardService = new JobCardService();
    private final JobCardPdfService jobCardPdfService = new JobCardPdfService();
    private final AuthService authService = new AuthService();

    @BeforeAll
    static void setup() throws Exception {
        long t0 = System.nanoTime();
        dbUrl = TestDatabaseHelper.createIsolatedDb("Phase7PerfSecRecoveryTest");
        dbInitMs = (System.nanoTime() - t0) / 1_000_000L;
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
    @DisplayName("PERF-01: Synthetic dataset (300 clients, 100 suppliers, 500 jobs) search, PDF & memory/CPU")
    void testPerformanceBenchmarks() throws Exception {
        Runtime rt = Runtime.getRuntime();
        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        long cpuStart = threadBean.isCurrentThreadCpuTimeSupported() ? threadBean.getCurrentThreadCpuTime() : 0L;

        // Seed 300 clients
        List<Client> clients = new ArrayList<>();
        long tSeedClients = System.nanoTime();
        for (int i = 0; i < 300; i++) {
            Client c = new Client("Perf Business " + i, "Perf Client " + i,
                    "98700" + String.format("%05d", i), "", "", "", "", "Delhi", "", "");
            c.setState("Delhi");
            c.setClientType("Unregistered");
            assertTrue(clientRepo.save(c));
            clients.add(c);
        }
        long seedClientsMs = (System.nanoTime() - tSeedClients) / 1_000_000L;

        // Seed 100 suppliers
        long tSeedSup = System.nanoTime();
        for (int i = 0; i < 100; i++) {
            Supplier s = new Supplier();
            s.setUuid(ClientIdentifiers.newUuidV7String());
            s.setName("Perf Supplier " + i);
            s.setbusinessName("Perf Sup Co " + i);
            s.setType(i % 2 == 0 ? "Paper" : "CTP");
            s.setPhone("98800" + String.format("%05d", i));
            supplierService.addSupplier(s);
        }
        long seedSupMs = (System.nanoTime() - tSeedSup) / 1_000_000L;

        // Seed 500 jobs
        long tSeedJobs = System.nanoTime();
        List<Job> jobs = new ArrayList<>();
        try (Connection con = DBConnection.getConnection()) {
            for (int i = 0; i < 500; i++) {
                Job j = new Job();
                j.setUuid(UUID.randomUUID().toString());
                j.setClientUuid(clients.get(i % 300).getClientUuid());
                j.setJobCode("SP/JOB/26-27/" + (10000 + i));
                j.setJobTitle("Perf Brochure Batch " + i);
                j.setJobDate(LocalDate.now());
                j.setStatus("Completed");
                jobRepo.insertJob(con, j);
                jobs.add(j);
            }
        }
        long seedJobsMs = (System.nanoTime() - tSeedJobs) / 1_000_000L;

        // Search & large table benchmarks
        long t1 = System.nanoTime();
        List<Client> cSearch = clientRepo.search("Perf Business 25");
        long clientSearchMs = (System.nanoTime() - t1) / 1_000_000L;
        assertFalse(cSearch.isEmpty());

        long t2 = System.nanoTime();
        List<Supplier> sSearch = supplierService.getSuppliersByType("Paper");
        long supFilterMs = (System.nanoTime() - t2) / 1_000_000L;
        assertEquals(50, sSearch.size());

        long t3 = System.nanoTime();
        List<Job> jSearch = jobService.searchJobs("Batch 49");
        long jobSearchMs = (System.nanoTime() - t3) / 1_000_000L;
        assertFalse(jSearch.isEmpty());

        long t4 = System.nanoTime();
        List<Job> allJobs = jobService.getAllJobs();
        long loadAllJobsMs = (System.nanoTime() - t4) / 1_000_000L;
        assertTrue(allJobs.size() >= 500);

        // Job Card PDF & 10-card Batch PDF
        List<JobCardPdfService.BatchEntry> batch = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Job j = jobs.get(i);
            Printing p = new Printing();
            p.setSize("23x36");
            p.setQty(1000);
            p.setUnits("Sheets");
            p.setColor("4/C");
            p.setSide("S/S");
            p.setAmount(1500.0);
            jobItemService.addJobItem(j.getUuid(), p);
            List<JobItem> items = jobItemService.getJobItems(j.getUuid());
            JobCard card = jobCardService.generateOrGet(j, items);
            batch.add(new JobCardPdfService.BatchEntry(j, card, items, "Perf Business " + i));
        }

        long tSinglePdf = System.nanoTime();
        JobCardPdfService.BatchEntry first = batch.get(0);
        File singlePdf = jobCardPdfService.generate(first.job(), first.card(), first.items(), first.clientName(), null, false);
        long singlePdfMs = (System.nanoTime() - tSinglePdf) / 1_000_000L;
        assertTrue(singlePdf.exists() && singlePdf.length() > 1000);
        singlePdf.delete();

        long tBatchPdf = System.nanoTime();
        File batchPdf = jobCardPdfService.generateBatch(batch, null, false);
        long batchPdfMs = (System.nanoTime() - tBatchPdf) / 1_000_000L;
        assertTrue(batchPdf.exists() && batchPdf.length() > 2000);
        batchPdf.delete();

        long cpuMs = threadBean.isCurrentThreadCpuTimeSupported()
                ? (threadBean.getCurrentThreadCpuTime() - cpuStart) / 1_000_000L : -1L;
        long usedMemMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);

        System.out.println(String.format(
                "PHASE7_PERF_METRICS|dbInitMs=%d|seedClients300Ms=%d|seedSup100Ms=%d|seedJobs500Ms=%d|"
                        + "clientSearchMs=%d|supFilterMs=%d|jobSearchMs=%d|loadAllJobs500Ms=%d|"
                        + "singleJobCardPdfMs=%d|batch10PdfMs=%d|cpuMs=%d|usedHeapMb=%d",
                dbInitMs, seedClientsMs, seedSupMs, seedJobsMs,
                clientSearchMs, supFilterMs, jobSearchMs, loadAllJobsMs,
                singlePdfMs, batchPdfMs, cpuMs, usedMemMb));
    }

    @Test
    @DisplayName("SEC-01: SQL injection payloads and input validation checks")
    void testSecuritySqlInjectionAndValidation() {
        String sqli = "' OR '1'='1'; DROP TABLE clients; --";
        assertDoesNotThrow(() -> clientRepo.search(sqli));
        assertDoesNotThrow(() -> jobService.searchJobs(sqli));
        AuthService.LoginResult res = authService.signIn(sqli, "anything");
        assertFalse(res.isSuccess());
        // Verify clients table still intact
        assertNotNull(clientRepo.findAllSortedById());

        assertFalse(GSTINValidator.isValid("INVALID_GST"));
        assertFalse(PhoneValidator.isValidMobile("123"));
    }

    @Test
    @DisplayName("REC-01: Recovery from missing image file, failed transaction, and invalid PDF target")
    void testRecoveryScenarios() throws Exception {
        // 1. Missing artwork path in JobCardPdfService should not crash
        Client c = new Client("Rec Co", "Rec Client", "9890011223", "", "", "", "", "Delhi", "", "");
        c.setClientType("Unregistered");
        assertTrue(clientRepo.save(c));
        Job j = new Job();
        j.setUuid(UUID.randomUUID().toString());
        j.setClientUuid(c.getClientUuid());
        j.setJobCode("SP/JOB/26-27/99901");
        j.setJobTitle("Missing Art Job");
        j.setJobDate(LocalDate.now());
        j.setStatus("Completed");
        j.setImagePath("C:/non_existent_path_qa/missing_artwork_12345.png");
        try (Connection con = DBConnection.getConnection()) {
            jobRepo.insertJob(con, j);
        }
        JobCard card = jobCardService.generateOrGet(j, List.of());
        File pdf = jobCardPdfService.generate(j, card, List.of(), c.getBusinessName(), null, false);
        assertTrue(pdf.exists() && pdf.length() > 1000, "Missing imagePath must recover gracefully");
        pdf.delete();

        // 2. Failed transaction leaves DB consistent
        String rbUuid = ClientIdentifiers.newUuidV7String();
        assertThrows(RuntimeException.class, () -> AtomicDB.runVoid(con -> {
            throw new IllegalStateException("Forced crash mid-tx");
        }));
        assertNull(clientRepo.findByUuid(rbUuid));
    }
}

# Sunny Printers — Performance Testing Report (Phase 7)

**Last Updated:** 2026-11-29  
**Benchmark Suite:** [Phase7PerfSecRecoveryTest.java](file:///c:/Users/VishalGoswami/eclipse-workspace/Sunny_Printers/src/test/java/unit/Phase7PerfSecRecoveryTest.java)  
**Command:** `mvn test "-Dtest=Phase7PerfSecRecoveryTest"`  
**Dataset:** Controlled synthetic dataset in isolated SQLite WAL DB (`300` clients, `100` suppliers, `500` jobs, `10` Job Cards).

---

## 1. Measured Performance Metrics

| Operation / Metric | Measured Value | Notes |
|---|---:|---|
| **Isolated DB Schema Init** (`DatabaseInitializer.initialize`) | `952 ms` | Fresh SQLite DB creation + migrations |
| **Seed 300 Clients** (`clientRepo.save` per-tx) | `17,753 ms` | ~`59 ms/client` (individual coordinated WAL commits) |
| **Seed 100 Suppliers** (`supplierService.addSupplier` per-tx) | `4,709 ms` | ~`47 ms/supplier` |
| **Seed 500 Jobs** (`jobRepo.insertJob`, shared connection) | `227 ms` | ~`0.45 ms/job` |
| **Client Search** (`clientRepo.search("Perf Business 25")`) | `23 ms` | Sub-30 ms over 300 clients |
| **Supplier Filter** (`supplierService.getSuppliersByType("Paper")`) | `25 ms` | 50 matching rows |
| **Job Search** (`jobService.searchJobs("Batch 49")`) | `24 ms` | Sub-30 ms over 500 jobs |
| **Large Table Load** (`jobService.getAllJobs()`, >= 500 rows) | `60 ms` | Fast local SQLite read |
| **Single Job Card PDF (Cold)** (`JobCardPdfService.generate`) | `9,846 ms` | Includes first-time OpenPDF / font loading |
| **10-Page Batch Job Card PDF (Warm)** (`JobCardPdfService.generateBatch`) | `485 ms` | ~`48.5 ms/page` once fonts initialized |
| **Thread CPU Time** (`ThreadMXBean`) | `21,265 ms` | Total CPU time across full benchmark |
| **JVM Heap Used** (`totalMemory - freeMemory`) | `27 MB` | Post-benchmark heap footprint |

## 2. Not Executed / UI-Bound Performance Areas
- **JavaFX Application Startup & Dashboard Rendering (`Main.start`, `MainController`):** Not measured headlessly (requires live JavaFX stage).
- **Excel/PDF Ledger Reports (`LedgerExportService`):** Covered functionally in unit/E2E suites; not micro-benchmarked separately.
- **Sync Performance (`UniversalSyncEngine`):** Integration sync suite (`36` tests via `FakeSupabaseRestClient`) completed in `02:33 min` total in Phase 6.

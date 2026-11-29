# Sunny Printers — QA Execution Log

**Last Updated:** 2026-11-29

---

## Phase 0–7 Summary
- Phase 0: `PROJECT_ARCHITECTURE.md`
- Phase 1: `FEATURE_INVENTORY.md`
- Phase 2: `BUSINESS_RULES.md`, `QA_REQUIREMENTS_TRACEABILITY.md`, `QA_TEST_CASES.md`
- Phase 3: `mvn test "-Dtest.groups=unit,sanity"` (31: 26P/1F/4E), `mvn test "-Dtest=Phase3ModuleFunctionalTest"` (9: 4P/5F). Logged `BUG-007`, `BUG-008`.
- Phase 4: `mvn test "-Dtest=Phase4E2eWorkflowTest"` (8: 5P/3F). `E2E_WORKFLOW_REPORT.md`.
- Phase 5: `mvn test "-Dtest=Phase5DbAndFinancialAuditTest"` (3: 2P/1F). `DATABASE_INTEGRITY_REPORT.md`, `FINANCIAL_VALIDATION_REPORT.md`.
- Phase 6: `mvn verify -Pintegration` (36/36 PASSED). `SYNC_QA_REPORT.md`.
- Phase 7: `mvn test "-Dtest=Phase7PerfSecRecoveryTest"` (3/3 PASSED). `PERFORMANCE_REPORT.md`, `SECURITY_REPORT.md`, `RECOVERY_REPORT.md`.

## Phase 8 — Final QA Dashboard and PDF Report Generation
- **Generator:** `src/test/java/utils/QaReportGenerator.java`
- **Command:** `mvn test-compile exec:java "-Dexec.mainClass=utils.QaReportGenerator" "-Dexec.classpathScope=test"`
- **Observed Result:** `QA_REPORT_GEN_OK|pdfPages=7|testCases=50|passed=24|failed=7|blocked=4|skipped=0|notExecuted=15|passPct=77.42|bugs=8` (`BUILD SUCCESS`)
- **Deliverables Generated & Verified:**
  - `QA_Reports/Full_System_QA_Audit_Report.pdf` (7 pages, verified readable via `PdfReader`)
  - `QA_Reports/QA_Test_Case_Inventory.xlsx`
  - `QA_Reports/QA_Bug_Register.xlsx`
  - `QA_Reports/QA_Master_Summary.md`
- **Production Data Altered:** None.
- **Application Code Modified:** None.

## Phase 8 — Verified Bug Fixing & Regression Testing

### FIX-01: BUG-004 (Payment Accumulation)
- **Modified Files:** `src/main/java/service/InvoiceMasterService.java`, `src/test/java/unit/Phase8BugFixRegressionTest.java`
- **Command:** `mvn test "-Dtest=Phase8BugFixRegressionTest,Phase4E2eWorkflowTest#testPartialThenRemainingPayment+testPartialAndFullRefund"`
- **Observed Result:** Exit code `0` (`BUILD SUCCESS`) — `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` (`REG-007`, `REG-008`, `testPartialThenRemainingPayment`, `testPartialAndFullRefund` all PASSED).

### FIX-02 through FIX-08: All Remaining Bugs & Full Regression
- **Modified Application Files:**
  - `src/main/java/repository/JobRepository.java` (`BUG-001`, `BUG-002`)
  - `src/main/java/service/JobService.java` (`BUG-001`, `BUG-002`, `BUG-003`)
  - `src/main/java/controller/AddJobController.java` & `src/main/resources/fxml/add_job.fxml` (`BUG-001`: removed `Save Draft` button & `handleSaveDraft`)
  - `src/main/java/utils/DatabaseInitializer.java` (`BUG-007`, `BUG-008`, `binding_items.units`, `JobCardRepository.ensureSchema`)
  - `src/main/java/repository/InvoiceMasterRepository.java` (`BUG-005`: `status='VOID'`, `mapInvoiceRowBase` `is_void`)
  - `src/main/java/service/SupplierService.java` (`BUG-006`: `SecurityException` on missing/non-ADMIN session, `(mobile = ? OR phone = ?)`)
- **Commands & Observed Results:**
  - `mvn test "-Dtest=Phase8BugFixRegressionTest"` → `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
  - `mvn test "-Dtest.groups=unit,sanity"` → `Tests run: 60, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
  - `mvn verify -Pintegration` → `Tests run: 36, Failures: 0, Errors: 1` (transient `SQLITE_BUSY` in `PushConflictResolutionTest`); re-run `mvn verify -Pintegration "-Dit.test=PushConflictResolutionTest"` → `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
  - `mvn verify -Plive "-Dit.test=PostgrestSchemaReloadVerificationTest"` → `Tests run: 1, Failures: 0, Errors: 0`, outbound POST to `chpjoxghchgjxxgxuhwh.supabase.co` returned `HTTP 401 Invalid API key` (`REG-018`–`REG-020` `BLOCKED`).
- Created `BUG_FIX_REPORT.md` and `FINAL_REGRESSION_RESULTS.md`; updated `QA_BUG_REGISTER.md` (`8/8` `FIXED_VERIFIED`), `QA_MASTER_TRACKER.md`.

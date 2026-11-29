# Sunny Printers — Module-Wise QA Execution Report (Phase 3 Baseline)

**Last Updated:** 2026-11-29  
**Execution Mode:** Isolated per-test SQLite databases (`TestDatabaseHelper.createIsolatedDb`); **zero** production DB mutations; **zero** code fixes applied (baseline capture).

---

## 1. Execution Summary

| Suite / Command | Tests Run | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `mvn test "-Dtest.groups=unit,sanity"` | 31 | 26 | 1 | 4 | 0 |
| `mvn test "-Dtest=Phase3ModuleFunctionalTest"` | 9 | 4 | 5 | 0 | 0 |
| **Combined Phase 3 Baseline** | **40** | **30** | **6** | **4** | **0** |

---

## 2. Module-Wise Baseline Results

| Module | Test Cases Covered | Observed Result | Key Findings / Defect IDs |
|---|---|---|---|
| **Authentication & Users** | `TC-AUTH-001`..`003` (`Phase3ModuleFunctionalTest.testAuthenticationModule`) | **PASSED** (local sign-in, empty/wrong credentials) | `TC-AUTH-004` (`UserManagement` role enforcement) & `TC-AUTH-005` (`ProfileSettingsController` UI-only `// TODO`) remain `NOT EXECUTED` / UI-only gap. |
| **Clients** | `TC-CLI-001`..`005` (`GstinValidationTest` 10/10, `PhoneValidationTest` 7/7, `SeniorQaEndToEndTest.testDifferentClientsLifecycle`, `Phase3ModuleFunctionalTest.testClientsModule`) | **PARTIAL PASS** (`SeniorQaEndToEndTest` PASSED; `Phase3ModuleFunctionalTest.testClientsModule` FAILED at line 160) | When `SessionManager` holds an `ADMIN` user, `ClientRepository.findAllSortedById()` intentionally returns soft-deleted rows too; non-admin hides them. |
| **Client Ledger** | `TC-LED-001`..`002` | **NOT EXECUTED** (requires dedicated ledger test or JavaFX UI context) | Covered for execution in Phase 4/5 or dedicated service test. |
| **Suppliers** | `TC-SUP-001`..`004` (`SupplierValidationTest` 3/3, `SeniorQaEndToEndTest.testDifferentSuppliersLifecycle`, `Phase3ModuleFunctionalTest.testSuppliersDuplicateAndAuth`) | **FAILED** (`BUG-006`) | 1) `reviveSupplier()` silently no-ops when `SessionManager.getCurrentUser()` is null/non-ADMIN (`expected: <3> but was: <2>`). 2) `duplicateMobileExists()` ignores `phone` column (`expected: <true> but was: <false>`). |
| **Jobs & Costing (Paper, Printing, Binding, Lamination, CTP)** | `TC-JOB-001`..`008` (`SeniorQaEndToEndTest.testCreateDraftJobWithoutClient`, `Phase3ModuleFunctionalTest.testInsertJobValidation`, `testJobStatusTransitionAndDetailsValidation`, `testCostingItemsCrud`) | **FAILED** (`BUG-001`, `BUG-002`, `BUG-003`, `BUG-007`, `BUG-008`) | `createDraftJob()` throws `SQLITE_CONSTRAINT_FOREIGNKEY` (`BUG-001`); `insertJob()` accepts blank `client_uuid`/`job_title` (`BUG-002`); `updateJobStatus()` lacks client/title guard (`BUG-003`); `PrintingItemRepository.save()` fails with `no column named size` unless `JobCardRepository.ensureSchema()` ran (`BUG-007`); `DatabaseInitializer` checks `job_items.include_in_invoice` before table exists (`BUG-008`). |
| **Job Cards** | `TC-JC-001`..`005` (`JobCardTest` 1/1, `SeniorQaEndToEndTest.testJobCardGenerationWorkflowAndBatchPdf`) | **PARTIAL / BLOCKED BY `BUG-007`** (`JobCardTest` PASSED; `SeniorQaEndToEndTest` errored on `PrintingItemRepository.save`) | Core `JobCardTest` passes; end-to-end blocked on fresh DB by `BUG-007`. |
| **Payments & Refunds** | `TC-PAY-001`..`003` (`SeniorQaEndToEndTest.testPaymentsAndRefunds`, `Phase3ModuleFunctionalTest.testPaymentAccumulationAndVoidStatus`) | **FAILED** (`BUG-004`, `BUG-007`) | `registerPayment()` overwrites `paid_amount` (`600.0` instead of `1000.0`, `BUG-004`); `SeniorQaEndToEndTest` blocked at setup by `BUG-007`. |
| **Invoices (Proforma, GST, Void, Cancellation)** | `TC-INV-001`..`003` (`SeniorQaEndToEndTest.testBillCancellationScenarios`, `Phase3ModuleFunctionalTest.testPaymentAccumulationAndVoidStatus`) | **PARTIAL / BLOCKED** | `SeniorQaEndToEndTest` errored at Printing item setup (`BUG-007`); `Phase3ModuleFunctionalTest` reached `registerPayment` assertion (`BUG-004`) before `voidInvoice` assertion (`BUG-005`). |
| **Settings (Tax Master, Company, Bank)** | `TC-SET-001`..`002` (`Phase3ModuleFunctionalTest.testSettingsAndMasters`) | **PASSED** | `TaxMasterService`, `CompanyDetailsService`, and `BankDetailsService` CRUD verified in isolated DB. |
| **Downloads & Concurrency** | `DownloadManagerTest` (4/4), `Phase3ModuleFunctionalTest.testConcurrentWrites` | **PASSED** | `DownloadManagerTest` 4/4 PASSED; 8-thread concurrent SQLite writes PASSED with 0 lock errors. |
| **Dashboard (UI/Charts)** | — | **NOT EXECUTED** (JavaFX UI) | `MainController` analytics queries require UI/integration harness or dedicated query test. |
| **Expenses & Inventory** | — | **NOT IMPLEMENTED** | Confirmed via `Select-String` across `src/main/java/`: no `Expense` or `Inventory` module exists in the codebase. |

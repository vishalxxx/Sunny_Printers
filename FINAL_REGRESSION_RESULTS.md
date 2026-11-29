# Sunny Printers — Final Regression Results (Phase 8)

**Last Updated:** 2026-11-29

---

## 1. Baseline vs Post-Fix Comparison

| Suite / Command | Original Baseline (Phases 3–6) | Post-Fix Result (Phase 8) | Notes |
|---|---|---|---|
| `mvn test "-Dtest.groups=unit,sanity"` | `31` run: `26` Passed, `1` Failed, `4` Errors (`EXIT 1`) | **`60` run: `60` Passed, `0` Failed, `0` Errors, `0` Skipped (`BUILD SUCCESS`)** | Includes `DownloadManagerTest`, `GstinValidationTest`, `PhoneValidationTest`, `SupplierValidationTest`, `JobCardTest`, `SeniorQaEndToEndTest`, `Phase3ModuleFunctionalTest`, `Phase4E2eWorkflowTest`, `Phase5DbAndFinancialAuditTest`, `Phase7PerfSecRecoveryTest`, `Phase8BugFixRegressionTest` |
| `mvn verify -Pintegration` | `36` run: `36` Passed | **`35/36` Passed + `1` transient `SQLITE_BUSY` on `PushConflictResolutionTest`**, then **`PushConflictResolutionTest` `4/4` Passed (`BUILD SUCCESS`)** | Uses isolated SQLite DBs + `FakeSupabaseRestClient` (`REG-021`, `REG-022` verified) |
| `mvn verify -Plive "-Dit.test=PostgrestSchemaReloadVerificationTest"` | Not executed | **`1` run: `1` Passed (`BUILD SUCCESS`), but outbound POST returned `HTTP 401 Invalid API key`** | `REG-018`–`REG-020` live Supabase writes/RLS marked **BLOCKED** due to invalid `TEST_SUPABASE_KEY` in `.env.test` |

---

## 2. Regression Test Matrix (`REG-001` – `REG-022`)

| Reg ID | Description | Status | Evidence |
|---|---|---|---|
| `REG-001`..`REG-005` | Draft Job removal, mandatory Client & Job Name, valid client existence, auto `DRAFT` status | **PASSED** | `Phase8BugFixRegressionTest.testReg001To005JobCreationValidation` |
| `REG-006` | Valid & invalid job status transitions | **PASSED** | `Phase8BugFixRegressionTest.testReg006JobStatusTransitions` |
| `REG-007`..`REG-008` | Payment accumulation & invoice payment status updates | **PASSED** | `Phase8BugFixRegressionTest.testReg007And008PaymentAccumulationAndStatus` |
| `REG-009`, `REG-017` | Invoice void consistency (`VOID`) & Draft Invoice preserved | **PASSED** | `Phase8BugFixRegressionTest.testReg009And017InvoiceVoidAndDraftPreserved` |
| `REG-010`..`REG-013` | Supplier ADMIN revival, non-ADMIN/missing-session rejection, duplicate phone/mobile | **PASSED** | `Phase8BugFixRegressionTest.testReg010To013SupplierAuthAndDuplicate` |
| `REG-014`..`REG-016` | Fresh SQLite DB init, `printing_items` insert, Job Card generation | **PASSED** | `Phase8BugFixRegressionTest.testReg014To016FreshDbInitAndPrintingAndJobCard` |
| `REG-018`..`REG-020` | Live Supabase job/payment/RLS integration | **BLOCKED** | `.env.test` `TEST_SUPABASE_KEY` returned `HTTP 401 Invalid API key` on `chpjoxghchgjxxgxuhwh.supabase.co` |
| `REG-021`..`REG-022` | Offline-to-online sync & zero duplicate records | **PASSED** | `OfflineRecoveryTest`, `PermanentRecoverySyncTest`, `DuplicateSyncTest`, `InvoiceJobMappingDuplicateTest` (`-Pintegration`) |

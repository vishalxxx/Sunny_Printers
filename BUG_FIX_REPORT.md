# Sunny Printers — Bug Fix Report (Phase 8)

**Date:** 2026-11-29  
**Scope:** Remediation of all 8 registered defects (`BUG-001`–`BUG-008`) plus `binding_items.units` fresh-init schema parity discovered during regression.

---

## 1. Summary of Implemented Fixes

| Bug ID | Root Cause | Fix Implemented | Modified File(s) | Verification |
|---|---|---|---|---|
| `BUG-001` | Unvalidated `createDraftJob()` / `insertDraftJob()` inserted `client_uuid=''` & `job_title=NULL`, plus "Save Draft" button in `add_job.fxml`. | Removed `createDraftJob()`, `insertDraftJob()`, `findLatestDraftJob()`, `getLatestDraftJob()`, `handleSaveDraft()`, and `Save Draft` button; added `JobService.createJob(clientUuid, jobTitle, jobDate)` defaulting status to `DRAFT`. | `JobService.java`, `JobRepository.java`, `AddJobController.java`, `add_job.fxml` | `REG-001`–`REG-005` (`6/6` PASSED) |
| `BUG-002` | `insertJob` & `assignClient` lacked validation for client UUID, active client existence, and job title. | Added `IllegalArgumentException` guards + `clients` existence check (`COALESCE(is_deleted,0)=0`) in `JobRepository.insertJob` & `JobService.assignClient`. | `JobRepository.java`, `JobService.java` | `REG-002`–`REG-005`, `Phase3ModuleFunctionalTest` (`PASSED`) |
| `BUG-003` | `JobService.updateJobStatus` accepted arbitrary statuses and allowed transitions on incomplete/cancelled jobs. | Added `SUPPORTED_JOB_STATUSES` check, mandatory `client_uuid`/`job_title` verification, and `Cancelled`/`Completed` transition guards. | `JobService.java` | `REG-006`, `Phase3ModuleFunctionalTest` (`PASSED`) |
| `BUG-004` | `InvoiceMasterService.registerPayment` overwrote `paid_amount = amount` instead of accumulating. | Loaded existing `InvoiceMaster` inside `AtomicDB.runExclusiveVoid`, accumulated `existingPaid + amount`, validated `amount > 0`, clamped `due_amount >= 0`. | `InvoiceMasterService.java` | `REG-007`, `REG-008`, `Phase4E2eWorkflowTest` (`PASSED`) |
| `BUG-005` | `voidInvoice` omitted `status = 'VOID'`, and `mapInvoiceRowBase` did not map `is_void`. | Added `status = 'VOID'` in `voidInvoice` SQL and mapped `is_void`, `void_reason`, `void_date` in `mapInvoiceRowBase`. | `InvoiceMasterRepository.java` | `REG-009`, `SeniorQaEndToEndTest` (`PASSED`) |
| `BUG-006` | `SupplierService.reviveSupplier` silently no-oped on null/non-ADMIN session; `duplicateMobileExists` ignored `phone`. | Explicitly threw `SecurityException` for missing/non-ADMIN session; updated SQL to `(mobile = ? OR phone = ?)`. | `SupplierService.java` | `REG-010`–`REG-013`, `SeniorQaEndToEndTest` (`PASSED`) |
| `BUG-007` | Fresh DB init omitted `printing_items.size`, `binding_items.units`, and `job_cards`. | Added `size` and `units` columns + `ALTER TABLE` migrations and `JobCardRepository.ensureSchema(conn)` to `DatabaseInitializer.initialize()`. | `DatabaseInitializer.java` | `REG-014`–`REG-016`, `SeniorQaEndToEndTest` (`PASSED`) |
| `BUG-008` | `DatabaseInitializer` checked `job_items.include_in_invoice` before `JOB_ITEMS_DDL` created `job_items`. | Moved `include_in_invoice` migration immediately after `stmt.execute(JOB_ITEMS_DDL)`. | `DatabaseInitializer.java` | Zero `no such table: job_items` errors (`PASSED`) |

## 2. Remaining / Blocked Items
- **Live Supabase Testing DB (`REG-018`–`REG-020`):** `PostgrestSchemaReloadVerificationTest` connected to `https://chpjoxghchgjxxgxuhwh.supabase.co/rest/v1/bank_details` and received `HTTP 401 Invalid API key` from `.env.test`'s `TEST_SUPABASE_KEY`. Remote live Supabase write/RLS verification is therefore `BLOCKED` until a valid test API key is placed in `.env.test`.
- **Historical Production Draft Jobs:** Production DB (`~/.sunnyprinters/database.db`) was not altered. Any pre-existing `DRAFT` rows with empty `client_uuid` or `job_title` should be reviewed/cleaned via a safe one-time SQL audit query before enforcing DB-level `CHECK` constraints in production.

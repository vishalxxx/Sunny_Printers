# Sunny Printers — Business Rules & Compliance Audit

**Last Updated:** 2026-11-29  
**Audit Basis:** Direct inspection of `service/`, `repository/`, `controller/`, and `utils/` in `Sunny_Printers` (`v6.0.7`).  
**Note:** No application code was modified in Phase 2.

---

## 1. Mandatory Business Rules (1–7)

| Rule ID | Mandatory Rule | Actual Implementation & Compliance Status | Identified Violation(s) / Bug ID |
|---|---|---|---|
| **BR-M01** | **Client Name is mandatory for every job.** | **VIOLATED:** `JobRepository.insertDraftJob(Connection)` inserts `client_uuid = ''`. `JobRepository.insertJob(Job)` converts `null` `clientUuid` to `""`. `JobService.assignClient(Job, String)` accepts null/blank `clientUuid`. | `BUG-001`, `BUG-002` |
| **BR-M02** | **Job Name is mandatory for every job.** | **VIOLATED:** `JobRepository.insertDraftJob(Connection)` inserts `job_title = NULL`. `JobRepository.insertJob(Job)` does not reject null/blank `jobTitle`. (`JobService.updateJobDetails` does throw `IllegalArgumentException` when `jobName` is null/blank.) | `BUG-001`, `BUG-002` |
| **BR-M03** | **Draft jobs must also satisfy both requirements (Client Name and Job Name).** | **VIOLATED:** `JobService.createDraftJob()` delegates to `insertDraftJob(con)` with `client_uuid = ''` and `job_title = NULL`. `JobService.updateJobStatus(jobUuid, status)` also transitions status (`In Progress`, `Completed`, etc.) without checking `client_uuid` or `job_title`. | `BUG-001`, `BUG-003` |
| **BR-M04** | **Invalid jobs must not be saved.** | **VIOLATED:** No service/repository guard prevents invalid jobs from reaching SQLite; `insertDraftJob` / `insertJob` either persist blank/null fields or fail with raw `SQLITE_CONSTRAINT_FOREIGNKEY` when `PRAGMA foreign_keys = ON`. | `BUG-001`, `BUG-002` |
| **BR-M05** | **Job cancellation must not incorrectly delete financial history.** | **IMPLEMENTED (with audit & refund/reallocation):** `InvoiceMasterService` preserves `payments` and `payment_allocations`, logs to `job_cancellation_audit`, and marks excess freed allocations as `REFUND_PENDING` (creating negative refund-pending payment records) rather than deleting payment history. Proforma/Draft cancellation supports `cancelJobs` flag (`Completed` vs `Cancelled`). | Compliant (requires Phase 3/4 runtime verification) |
| **BR-M06** | **Payments and refunds must maintain accurate balances.** | **PARTIALLY VIOLATED:** `refundAdvanceForInvoice` inserts negative `payments` (`type = 'Refund'`) & `payment_allocations`, and updates `paid_amount = paid_amount - ?`, `due_amount = due_amount + ?`, `payment_status = 'REFUNDED'`. However, `InvoiceMasterService.registerPayment(invoiceUuid, amount, totalDue)` overwrites `paid_amount = amount` instead of accumulating `existingPaid + amount`. | `BUG-004` |
| **BR-M07** | **Duplicate transactions must be prevented where applicable.** | **PARTIALLY IMPLEMENTED:** `ClientRepository` checks duplicate GSTIN & mobile; `SupplierService` checks duplicate GSTIN & mobile (though `duplicateMobileExists` checks `mobile` column only, not `phone` — `BUG-006`); `JobCardService` prevents duplicate cards per `job_uuid` (1-to-1); `InvoiceMasterService` avoids duplicate `invoice_job_mapping` inserts and monthly invoice duplicates. | `BUG-006` (Suppliers phone/mobile check) |

---

## 2. Module-Wise Business Rules (Observed from Source)

### 2.1 Authentication & User Management (`AuthService`, `UserRepository`, `UserManagementController`, `ProfileSettingsController`)
- **BR-AUTH-01 (Offline-First Login):** `AuthService.signIn(loginId, password)` authenticates against local SQLite `users` first; only falls back to Supabase Auth if local auth fails and `loginId` contains `@`.
- **BR-AUTH-02 (Empty Credential Guard):** Blank `loginId` or empty `password` returns `AuthOutcome.INVALID_CREDENTIALS` without DB authentication.
- **BR-AUTH-03 (Role-Based Actions):** Privileged actions such as `SupplierService.reviveSupplier` check `SessionManager.getCurrentUser()` for `ADMIN` role (**GAP `BUG-006`**: silently no-ops instead of throwing/returning error when unauthenticated or non-ADMIN).
- **BR-AUTH-04 (Profile Settings — Incomplete):** `ProfileSettingsController.handleSave()` validates password match in UI, but password/photo DB persistence is marked `// TODO` (UI-only, in-memory session update only).

### 2.2 Clients (`ClientService`, `ClientRepository`, `ClientFormController`, `ClientProfileController`)
- **BR-CLI-01 (B2B vs B2C & GSTIN):** `GSTINValidator` validates 15-character GSTIN format when provided; B2C/Unregistered clients are supported without GSTIN.
- **BR-CLI-02 (Phone Validation):** `PhoneValidator` validates mobile numbers.
- **BR-CLI-03 (Uniqueness):** `ClientRepository` provides duplicate GSTIN and duplicate mobile checks excluding the current `uuid` on edit.
- **BR-CLI-04 (Soft Delete & Revive):** Deleting a client sets `is_deleted = 1`, `sync_status = 'PENDING'`; deleted clients are excluded from active queries and can be revived.

### 2.3 Suppliers (`SupplierService`, `SupplierRepository`, `AddSupplierController`, `ViewSuppliersController`)
- **BR-SUP-01 (Supplier Types):** Suppliers are categorized by type (e.g., `Paper`, `CTP`, `Binding`, `Lamination`) and filterable by type.
- **BR-SUP-02 (Uniqueness):** `SupplierService` checks duplicate GSTIN and duplicate mobile excluding self (**GAP `BUG-006`**: `duplicateMobileExists` checks `mobile` but not `phone`).
- **BR-SUP-03 (Soft Delete & Admin Revive):** Soft-delete hides inactive suppliers; `reviveSupplier` requires `ADMIN` session role.

### 2.4 Jobs & Job Costing (`JobService`, `JobRepository`, `JobItemService`, `AddJobController`, `EditJobController`)
- **BR-JOB-01 (Job Status Lifecycle):** Jobs transition across `DRAFT`, `Created`, `In Progress`, `Completed`, and `Cancelled`.
- **BR-JOB-02 (Costing Line Items):** A job aggregates costing items across `printing_items`, `paper_items`, `binding_items`, `lamination_items`, and `ctp_items` via `job_items` (`include_in_invoice` flag controls invoice inclusion).
- **BR-JOB-03 (Printing & Binding Dimensions):** Printing records include `printing_size`; Binding records include `unit`; CTP records track backing status.
- **BR-JOB-04 (Mandatory Client & Job Name):** Covered by `BR-M01`–`BR-M04` (**Violated in `BUG-001`–`BUG-003`**).

### 2.5 Job Cards (`JobCardService`, `JobCardRepository`, `JobCardPdfService`, `JobCardController`, `ViewJobCardsController`)
- **BR-JC-01 (1-to-1 Job Card Mapping):** Each `job_uuid` maps to at most one Job Card (`jobCardNumber == jobCode`); regenerating returns the existing card without creating duplicates.
- **BR-JC-02 (Status Synchronization):** `JobCardService.getAllJobCards()` reflects the parent `jobs.status`.
- **BR-JC-03 (Spec Formatting & PDF):** CTP quantity appends backing status if present; Lamination maps quantity + unit + size + type + side; supports English, Hindi, and multi-page batch PDF generation via OpenPDF.

### 2.6 Invoicing & GST (`InvoiceMasterService`, `InvoiceMasterRepository`, `InvoiceBuilderService`, `GenerateInvoiceController`, `GenerateGSTInvoiceController`, `ViewInvoicesController`)
- **BR-INV-01 (Invoice Statuses):** Invoices support `DRAFT`, `FINAL`, `CANCELLED`, and `VOID` states (**GAP `BUG-005`**: `voidInvoice` sets `is_void = 1` and `payment_status = 'VOID'` but leaves `status = 'FINAL'`).
- **BR-INV-02 (Numbering):** Temporary numbers (`TEMP-PI-*`, `TEMP-INV-*`) are allocated offline and promoted to final FY sequences on sync (`UniversalNumberAllocator` / `TemporaryNumberEngine`).
- **BR-INV-03 (Job Linking & Unlinking):** `invoice_job_mapping` links completed jobs to invoices; deleting a `DRAFT` GST invoice or cancelling a Proforma invoice with `cancelJobs = false` reverts linked jobs to `Completed`.
- **BR-INV-04 (Credit/Debit Notes):** `CreditDebitNoteController` persists adjustments to `invoice_adjustments`; legacy `CreditNoteController` and `DebitNoteController` are UI-only without DB persistence.

### 2.7 Payments, Allocations & Refunds (`RecordPaymentController`, `PaymentHistoryController`, `InvoiceMasterService`, `PaymentRepository`)
- **BR-PAY-01 (Payment Allocation):** Payments allocate against one or more outstanding invoices in `payment_allocations`, updating `paid_amount`, `due_amount`, and `payment_status` (`UNPAID`, `PARTIAL_PAID`, `PAID`).
- **BR-PAY-02 (Deallocation & Soft Delete):** Deallocating/deleting payment allocations soft-deletes rows (`is_deleted = 1`, `sync_status = 'PENDING'`) and resets invoice `paid_amount`/`payment_status`.
- **BR-PAY-03 (Advance & Refund):** Excess or freed funds can be marked `KEPT_AS_ADVANCE` or `REFUNDED` (`refundAdvanceForInvoice` records negative `payments` with `type = 'Refund'`).

### 2.8 Settings, Tax Master, Sync & Concurrency (`TaxMasterService`, `SystemSettingsController`, `UniversalSyncEngine`, `DBConnection`)
- **BR-SYS-01 (Tax / HSN-SAC Master):** Tax rates and HSN/SAC codes support add, edit, active/inactive toggle, and GST calculation.
- **BR-SYS-02 (SQLite Write Coordination & FK Integrity):** All DB connections use `WriteCoordinatedConnection` + `PRAGMA foreign_keys = ON` (`DBConnection`).
- **BR-SYS-03 (FK-Ordered Sync):** `UniversalSyncEngine` promotes `TEMP-*` numbers, pushes `number_sequences`, then pushes `Client -> Invoice -> Job -> Payment -> Other` in FK-safe order, and resolves conflicts via `SyncConflictResolver`.

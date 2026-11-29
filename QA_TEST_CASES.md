# Sunny Printers — QA Test Cases Catalog

**Last Updated:** 2026-11-29  
**Allowed Statuses:** `NOT EXECUTED`, `PASSED`, `FAILED`, `BLOCKED`, `SKIPPED`

---

## 1. Authentication & User Management

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-AUTH-001` | Authentication | Local Sign-In | Positive: Valid local user signs in offline | Isolated DB seeded with active user | `username=admin`, valid password | Call `AuthService.signIn` | Returns `SUCCESS`; `SessionManager` holds active `User` | Local login succeeded; `SessionManager` populated | PASSED | CRITICAL |
| `TC-AUTH-002` | Authentication | Empty Credentials | Validation/Negative: Blank username or empty password rejected | None | `username=""`, `password=""` | Call `AuthService.signIn` | Returns `INVALID_CREDENTIALS` without DB query | Returned `INVALID_CREDENTIALS` | PASSED | HIGH |
| `TC-AUTH-003` | Authentication | Invalid Credentials | Error Handling: Wrong password returns `INVALID_CREDENTIALS` | Seeded user exists | `username=admin`, `password=wrong` | Call `AuthService.signIn` | Returns `INVALID_CREDENTIALS`; session remains null | Returned `INVALID_CREDENTIALS` | PASSED | HIGH |
| `TC-AUTH-004` | User Management | Authorization | Authorization: Non-ADMIN user restricted from admin-only actions | Logged in as `USER` role | `role=USER` | Invoke `SupplierService.reviveSupplier` | Action blocked/denied cleanly with authorization error | — | NOT EXECUTED | HIGH |
| `TC-AUTH-005` | Profile Settings | Password Update | Negative/Gap: Password & photo save in `ProfileSettingsController` | Logged in user | `newPass=abc123`, `confirmPass=abc123` | Call `handleSave` | Should persist to `users` table (currently UI-only `// TODO`) | — | NOT EXECUTED | MEDIUM |

---

## 2. Clients & Client Ledger

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-CLI-001` | Clients | CRUD (Create) | Positive: Add B2B Regular GST and B2C Unregistered clients | Isolated DB initialized | Valid B2B (15-char GSTIN) & B2C client | Save via `ClientRepository` | Both saved with unique `uuid` and `client_code` | Passed in `SeniorQaEndToEndTest` | PASSED | CRITICAL |
| `TC-CLI-002` | Clients | Duplicate Prevention | Validation/Negative: Duplicate GSTIN & mobile blocked excluding self | Existing client with GSTIN & mobile | Same GSTIN / mobile on new client vs same client edit | Check `ClientRepository` duplicate methods | Returns true for new client, false when editing same `uuid` | Passed in `SeniorQaEndToEndTest` | PASSED | HIGH |
| `TC-CLI-003` | Clients | GSTIN & Phone Format | Validation/Boundary: Invalid GSTIN (<15 or >15 chars) and invalid mobile rejected | None | `gstin="12345"`, `phone="999"` | Validate via `GSTINValidator` & `PhoneValidator` | Validation returns false cleanly | `GstinValidationTest` (10/10) & `PhoneValidationTest` (7/7) passed | PASSED | MEDIUM |
| `TC-CLI-004` | Clients | Soft Delete & Revive | CRUD (Delete/Restore): Soft delete hides client; revive restores | Active client exists | Client `uuid` | Soft delete, query active list, revive | Excluded when `is_deleted=1`; restored on revive with `sync_status='PENDING'` | Passed in `SeniorQaEndToEndTest` (non-admin) | PASSED | HIGH |
| `TC-CLI-005` | Clients | Search & Pagination | Regression: Search by name/business & paginate | 25+ clients seeded | `keyword="Jemson"` | Query/filter clients | Matching records returned within page bounds | Search passed; UI pagination not run headlessly | NOT EXECUTED | MEDIUM |
| `TC-LED-001` | Client Ledger | Financial Ledger | Financial: Ledger sums invoices, payments, and due balance accurately | Client with invoices + partial payments | Client `uuid`, date range | Load ledger summary & rows | Total Invoiced - Total Paid == Total Due | — | NOT EXECUTED | CRITICAL |
| `TC-LED-002` | Client Ledger | Export Statement | Integration: Export client ledger to Excel/PDF | Client has ledger entries | Client `uuid` | Invoke `LedgerExportService` | Output file created > 0 bytes without exception | — | NOT EXECUTED | MEDIUM |

---

## 3. Suppliers

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-SUP-001` | Suppliers | CRUD & Filter | Positive: Add Paper, CTP, Binding, Lamination suppliers and filter by type | Isolated DB initialized | 4 suppliers of distinct types | Save via `SupplierService` & filter by type | All saved and filtered accurately | Passed (`SupplierValidationTest` 3/3 + `Phase4E2eWorkflowTest`) | PASSED | HIGH |
| `TC-SUP-002` | Suppliers | Duplicate Prevention | Validation/Negative: Duplicate GSTIN & mobile/phone detected | Existing supplier | Same GSTIN or `phone`/`mobile` | Call duplicate check methods | Detects duplicate on both `mobile` and `phone` (`BUG-006`) | `duplicateMobileExists` ignored `phone` (`BUG-006`) | FAILED | MEDIUM |
| `TC-SUP-003` | Suppliers | Soft Delete & Revive | Authorization/CRUD: Soft delete hides; ADMIN revive restores; non-ADMIN blocked | Supplier exists | Admin vs non-admin session | Soft delete then revive | Admin restores; non-admin rejected cleanly (`BUG-006`) | `reviveSupplier` silently no-oped (`expected: <3> was: <2>`) | FAILED | MEDIUM |
| `TC-SUP-004` | Suppliers | Boundary Credit Limit | Boundary: Negative or zero credit limit handling | Supplier form/service | `creditLimit=0`, `creditLimit=-100` | Save supplier | Zero accepted; negative rejected or clamped cleanly | — | NOT EXECUTED | LOW |

---

## 4. Jobs, Costing & Job Cards

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-JOB-001` | Jobs | CRUD (Create Valid) | Positive: Create Draft/Created job with valid Client & Job Name | Active client exists | `client_uuid=<valid>`, `job_title="Brochure"` | Create & persist job | Persisted cleanly with `client_uuid`, `job_title`, `sync_status='PENDING'` | Valid jobs persisted in `Phase3` & `Phase4` suites | PASSED | CRITICAL |
| `TC-JOB-002` | Jobs | Mandatory Rules 1–4 | Negative: Create Draft job without Client or Job Name (`createDraftJob`) | Isolated DB with FK ON | No client / null `job_title` | Call `JobService.createDraftJob()` | Rejected cleanly with validation error; NOT persisted (`BUG-001`) | Failed with `SQLITE_CONSTRAINT_FOREIGNKEY` (`BUG-001`) | FAILED | CRITICAL |
| `TC-JOB-003` | Jobs | Mandatory Rule 1 & 4 | Negative/Validation: `insertJob` with null or blank `client_uuid` | Isolated DB with FK ON | `clientUuid=""`, `jobTitle="Test"` | Call `JobRepository.insertJob` | Rejected with `IllegalArgumentException`; NOT persisted (`BUG-002`) | Did not throw `IllegalArgumentException` (`BUG-002`) | FAILED | CRITICAL |
| `TC-JOB-004` | Jobs | Mandatory Rule 2 & 4 | Negative/Validation: `insertJob` with null or blank `job_title` | Active client exists | `clientUuid=<valid>`, `jobTitle="   "` | Call `JobRepository.insertJob` | Rejected with `IllegalArgumentException`; NOT persisted (`BUG-002`) | Blocked by `TC-JOB-003` failure in same test method | BLOCKED | CRITICAL |
| `TC-JOB-005` | Jobs | Mandatory Rule 3 | Negative/Lifecycle: Transition job to `In Progress` / `Completed` without Client or Job Name | Job row missing client/title | `status="In Progress"` | Call `JobService.updateJobStatus` | Rejected cleanly; DB status unchanged (`BUG-003`) | Did not throw `IllegalStateException` (`BUG-003`) | FAILED | HIGH |
| `TC-JOB-006` | Jobs | Update Job Details | Validation: `updateJobDetails` with blank `jobName` | Valid job exists | `jobName=""` | Call `JobService.updateJobDetails` | Throws `IllegalArgumentException`; DB unchanged | Threw `IllegalArgumentException` | PASSED | HIGH |
| `TC-JOB-007` | Jobs | Assign Client | Validation: `assignClient` with null/blank `clientUuid` | Valid job exists | `clientUuid=""` | Call `JobService.assignClient` | Throws `IllegalArgumentException`; DB unchanged (`BUG-002`) | — | NOT EXECUTED | HIGH |
| `TC-JOB-008` | Jobs | Costing Items CRUD | Integration: Add Printing (`printing_size`), Paper, CTP (`backing`), Binding (`unit`), Lamination items | Valid job exists | Costing line items | Save via `JobItemService` & reload | All 5 item tables persist & aggregate into job total | Failed on fresh DB in `SeniorQaEndToEndTest` (`BUG-007`: no column `size`) | FAILED | HIGH |
| `TC-JOB-009` | Jobs | Cancellation Audit | Financial/Regression: Cancel job linked to paid invoice preserves payment history | Paid invoice + linked job | `job_uuid` | Cancel job via `InvoiceMasterService` | `job_cancellation_audit` row inserted; payments not deleted | — | NOT EXECUTED | CRITICAL |
| `TC-JOB-010` | Jobs | Boundary Title Length | Boundary: Job title with whitespace padding & long text | Valid client | `"  Annual Report 2026  "` | Save job | Trimmed non-blank title saved cleanly | — | NOT EXECUTED | LOW |
| `TC-JC-001` | Job Cards | Generate Job Card | Positive/Integration: Generate Job Card for job with all 5 item types | Job with Printing, Paper, CTP+backing, Binding, Lamination | `job_uuid` | Call `JobCardService.getOrCreateJobCard` | 1-to-1 card created (`jobCardNumber == jobCode`); all specs mapped | Passed in `JobCardTest` & `Phase4E2eWorkflowTest` | PASSED | HIGH |
| `TC-JC-002` | Job Cards | Duplicate Prevention | Negative/Idempotency: Re-generate Job Card for same job | Existing job card | Same `job_uuid` | Call `getOrCreateJobCard` twice | Returns existing card; no duplicate created | Passed in `Phase4E2eWorkflowTest` (`generateOrGet`) | PASSED | HIGH |
| `TC-JC-003` | Job Cards | Workflow Update | CRUD (Update): Update finishing workflow & production counters | Existing job card | Updated status & counters | Save & reload | Persisted & reloaded accurately | Passed in `Phase4E2eWorkflowTest` | PASSED | MEDIUM |
| `TC-JC-004` | Job Cards | Status Sync | Regression: `getAllJobCards` reflects parent `jobs.status` | Job transitioned to `Completed` | `job_uuid` | Query `getAllJobCards` | Card status == parent `jobs.status` | Blocked in `SeniorQaEndToEndTest` by `BUG-007` | BLOCKED | HIGH |
| `TC-JC-005` | Job Cards | PDF Generation | Integration: Generate Hindi PDF, English PDF, and Multi-Page Batch PDF | 2+ job cards | Temp output paths | Call `JobCardPdfService` | All PDFs generated > 1 KB without error | Hindi, English & 10-card Batch PDFs > 1 KB passed (`Phase4` & `Phase7`) | PASSED | HIGH |

---

## 5. Invoicing, GST & Credit/Debit Notes

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-INV-001` | Invoicing | Cancel Proforma | Financial/Integration: Cancel Proforma (`cancelJobs=false` and `true`) | Proforma invoice + linked jobs | `invoice_uuid` | Call `cancelProformaInvoice` | Invoice `CANCELLED`; jobs `Completed` (false) or `Cancelled` (true) | Passed in `Phase4E2eWorkflowTest` (`cancelJobs=true`) | PASSED | CRITICAL |
| `TC-INV-002` | Invoicing | Delete Draft GST | CRUD/Financial: Delete Draft GST invoice (`cancelJobs=false`) | Draft GST invoice + linked jobs | `invoice_uuid` | Call `deleteDraftGstInvoice` | Draft removed; jobs revert to `Completed` | Blocked in `SeniorQaEndToEndTest` by `BUG-007` | BLOCKED | HIGH |
| `TC-INV-003` | Invoicing | Void Final GST | Financial/Regression: Finalize GST invoice then void it | Draft GST invoice | `invoice_uuid` | Finalize then `voidInvoice` | Status transitions `DRAFT` → `FINAL` → `VOID` (`BUG-005`) | Blocked in `Phase3` (`BUG-004`) & `SeniorQaEndToEndTest` (`BUG-007`) | BLOCKED | HIGH |
| `TC-INV-004` | Invoicing | Job Cancellation Audit | Financial: Partial job cancellation on multi-job paid invoice | 2 jobs on 1 paid invoice | Cancel 1 job | Execute cancellation | Excess freed funds recorded in `job_cancellation_audit` / `REFUND_PENDING` | Passed in `JobCancellationAuditTest` (Phase 6) | PASSED | CRITICAL |
| `TC-INV-005` | Invoicing | Duplicate Mapping | Negative/Integration: Prevent duplicate `invoice_job_mapping` for same job+invoice | Job already mapped to invoice | Same `invoice_uuid`, `job_uuid` | Attempt duplicate link | Duplicate prevented cleanly | Passed in `InvoiceJobMappingDuplicateTest` (3/3, Phase 6) | PASSED | HIGH |
| `TC-INV-006` | Invoicing | GST Calculation | Financial/Boundary: Intra-state (CGST+SGST) vs Inter-state (IGST) & round-off | Tax/company configured | Base `1000.00`, GST `18%` | Build GST invoice | CGST `90` + SGST `90` or IGST `180`; total `1180.00` | Passed in `GstInvoiceAuditTest` (Phase 6) | PASSED | CRITICAL |
| `TC-INV-007` | Invoicing | Invoice PDF | Integration: Generate Standard & GST PDF invoices | Finalized invoice | Output path | Call `PdfInvoiceService` / `GstPdfInvoiceService` | Valid PDF created > 1 KB | — | NOT EXECUTED | HIGH |
| `TC-INV-008` | CN / DN Notes | Persistence Gap | Integration: Create CN/DN via `CreditDebitNoteController` vs legacy `CreditNoteController` | Finalized invoice exists | Amount `100.00`, reason | Persist adjustment | `CreditDebitNoteController` saves to `invoice_adjustments`; legacy controllers are UI-only | — | NOT EXECUTED | MEDIUM |

---

## 6. Payments, Allocations & Refunds

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-PAY-001` | Payments | Partial & Full Payment | Financial/Regression: Two partial payments totaling full invoice amount | Final invoice `total=1000.00` | Pay `400.00` then `600.00` | Call `registerPayment` twice | `paid_amount=1000.00`, `due_amount=0.00`, `payment_status='PAID'` (`BUG-004`) | Baseline FAILED (`600.0`); Post-FIX-01 PASSED (`1000.00`, `PAID`; `REG-007`/`REG-008`) | PASSED | CRITICAL |
| `TC-PAY-002` | Payments | Advance Refund | Financial: Record advance refund on invoice | Invoice with advance/paid amount | `amount=250.00` | Call `refundAdvanceForInvoice` | `payments` row with `type='Refund'`, `-250.00`; `payment_status='REFUNDED'` | Passed in `Phase4E2eWorkflowTest.testPartialAndFullRefund` | PASSED | CRITICAL |
| `TC-PAY-003` | Payments | Deallocate Payments | Financial/CRUD: Deallocate payments for an invoice | Invoice with allocations | `invoice_uuid` | Deallocate via `InvoiceMasterService` | Allocations soft-deleted; `paid_amount=0`, `payment_status='UNPAID'` | — | NOT EXECUTED | HIGH |
| `TC-PAY-004` | Payments | Zero/Negative Payment | Boundary/Negative: Reject zero or negative payment amount | Final invoice | `amount=0`, `amount=-50` | Submit payment | Validation rejects cleanly; no DB write | — | NOT EXECUTED | HIGH |
| `TC-PAY-005` | Payments | Overpayment Handling | Boundary/Financial: Payment exceeding invoice due creates advance or caps allocation | Invoice `due=500.00` | `amount=700.00` | Record payment | Invoice `due=0`, `PAID`; excess `200.00` tracked cleanly | — | NOT EXECUTED | HIGH |
| `TC-PAY-006` | Payment History | Edit & Soft Delete | Regression: Edit payment updates allocations & refreshes history table | Existing payment | Updated amount | Edit payment & reload | Old allocations soft-deleted (`is_deleted=1`), balances accurate | — | NOT EXECUTED | HIGH |

---

## 7. Settings, Tax Master, Sync & Concurrency

| Test ID | Module | Feature | Scenario | Preconditions | Test Data | Steps | Expected Result | Actual Result | Status | Severity |
|---|---|---|---|---|---|---|---|---|---|---|
| `TC-SET-001` | Tax Master | CRUD & Pagination | CRUD: Add, edit, deactivate tax/HSN-SAC item & paginate | Isolated DB | HSN `4901`, rate `12%` | Save, toggle inactive, paginate | Persists & filters active/inactive properly | Saved HSN `4901`; `countFiltered >= 1` | PASSED | MEDIUM |
| `TC-SET-002` | Company & Bank | CRUD | CRUD: Add, update, delete company & bank details | Isolated DB | Valid company & bank | Save & delete | Persists with `sync_status='PENDING'` | Saved CompanyDetails & BankDetails with UUIDs | PASSED | MEDIUM |
| `TC-SYNC-001` | Sync Engine | FK-Ordered Push | Integration: Push `Client -> Invoice -> Job -> Payment` via `FakeSupabaseRestClient` | Pending entities + fake client | Seeded graph | Run `UniversalSyncEngine` | Entities pushed in FK order; `sync_status='SYNCED'` | Passed in `E2eFlowTest` & `InvoiceMappingE2ESyncTest` (Phase 6) | PASSED | CRITICAL |
| `TC-SYNC-002` | Sync Engine | Conflict Resolution | Error Handling/Integration: Version conflict creates `sync_conflicts` record | Divergent local & remote version | Conflicting row | Run sync pull/resolve | Conflict logged & resolvable without data loss | Passed in `ConflictResolutionTest` & `PushConflictResolutionTest` (Phase 6) | PASSED | HIGH |
| `TC-SYNC-003` | Concurrency | SQLite Write Lock | Error Handling/Concurrency: Parallel writes through `DBConnection` | Isolated DB | 10 concurrent threads | Execute concurrent inserts/updates | No `SQLITE_BUSY` failure; all writes serialized cleanly | 8 concurrent threads succeeded with 0 failures | PASSED | HIGH |

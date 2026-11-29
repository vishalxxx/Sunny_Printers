# Sunny Printers — QA Requirements Traceability Matrix

**Last Updated:** 2026-11-29

---

## 1. Mandatory Business Rules Traceability

| Rule ID | Requirement Description | Source Code Location(s) | Test Case ID(s) | Known Defect(s) |
|---|---|---|---|---|
| **BR-M01** | Client Name is mandatory for every job | `JobService.java`, `JobRepository.java`, `AddJobController.java` | `TC-JOB-001`, `TC-JOB-002`, `TC-JOB-003`, `TC-JOB-007` | `BUG-001`, `BUG-002` |
| **BR-M02** | Job Name is mandatory for every job | `JobService.java`, `JobRepository.java`, `AddJobController.java` | `TC-JOB-001`, `TC-JOB-002`, `TC-JOB-004`, `TC-JOB-006` | `BUG-001`, `BUG-002` |
| **BR-M03** | Draft jobs must satisfy both Client Name & Job Name | `JobService.createDraftJob`, `JobService.updateJobStatus`, `JobRepository.insertDraftJob` | `TC-JOB-002`, `TC-JOB-005`, `TC-JOB-008` | `BUG-001`, `BUG-003` |
| **BR-M04** | Invalid jobs must not be saved | `JobService.java`, `JobRepository.java` | `TC-JOB-002`, `TC-JOB-003`, `TC-JOB-004`, `TC-JOB-007` | `BUG-001`, `BUG-002` |
| **BR-M05** | Job cancellation must not incorrectly delete financial history | `InvoiceMasterService.java` (`job_cancellation_audit`, `cancelProformaInvoice`) | `TC-INV-001`, `TC-INV-004`, `TC-JOB-009` | — |
| **BR-M06** | Payments and refunds must maintain accurate balances | `InvoiceMasterService.java`, `RecordPaymentController.java`, `ClientLedgerController.java` | `TC-PAY-001`, `TC-PAY-002`, `TC-PAY-003`, `TC-PAY-004`, `TC-PAY-005`, `TC-LED-001` | `BUG-004` |
| **BR-M07** | Duplicate transactions must be prevented where applicable | `ClientRepository.java`, `SupplierService.java`, `JobCardService.java`, `InvoiceMasterService.java` | `TC-CLI-002`, `TC-SUP-002`, `TC-JC-002`, `TC-INV-005` | `BUG-006` |

---

## 2. Module-Level Traceability

| Module | Business Rule IDs | Test Case IDs |
|---|---|---|
| **Authentication & Users** | `BR-AUTH-01` .. `BR-AUTH-04` | `TC-AUTH-001` .. `TC-AUTH-005` |
| **Clients** | `BR-CLI-01` .. `BR-CLI-04` | `TC-CLI-001` .. `TC-CLI-005` |
| **Client Ledger** | `BR-M06` | `TC-LED-001`, `TC-LED-002` |
| **Suppliers** | `BR-SUP-01` .. `BR-SUP-03` | `TC-SUP-001` .. `TC-SUP-004` |
| **Jobs & Costing** | `BR-M01` .. `BR-M05`, `BR-JOB-01` .. `BR-JOB-04` | `TC-JOB-001` .. `TC-JOB-010` |
| **Job Cards** | `BR-JC-01` .. `BR-JC-03` | `TC-JC-001` .. `TC-JC-005` |
| **Invoicing & GST / CN-DN** | `BR-M05`, `BR-M07`, `BR-INV-01` .. `BR-INV-04` | `TC-INV-001` .. `TC-INV-008` |
| **Payments & Refunds** | `BR-M06`, `BR-PAY-01` .. `BR-PAY-03` | `TC-PAY-001` .. `TC-PAY-006` |
| **Settings & Tax Master** | `BR-SYS-01` | `TC-SET-001` .. `TC-SET-004` |
| **Sync & Concurrency** | `BR-SYS-02`, `BR-SYS-03` | `TC-SYNC-001` .. `TC-SYNC-003` |

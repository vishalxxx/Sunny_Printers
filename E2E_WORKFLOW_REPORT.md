# Sunny Printers — End-to-End Business Workflow Report (Phase 4)

**Last Updated:** 2026-11-29  
**Test Suite:** [Phase4E2eWorkflowTest.java](file:///c:/Users/VishalGoswami/eclipse-workspace/Sunny_Printers/src/test/java/unit/Phase4E2eWorkflowTest.java)  
**Command Executed:** `mvn test "-Dtest=Phase4E2eWorkflowTest"`  
**Execution Summary:** `Tests run: 8, Failures: 3, Errors: 0, Skipped: 0` (Isolated SQLite DB; **zero** production DB mutations; **zero** code fixes applied).

---

## Workflow Execution Matrix

| Workflow # | Scenario | Test Method | Observed Result | Status | Notes / Findings |
|---|---|---|---|---|---|
| **1** | Client creation → Completed printing job → Invoice → Final payment | `testClientToCompletedJobAndFinalPayment` | Invoice created & `PAID` (`5000.0`); job status transitioned to `"Invoice Drafted"` (test asserted `"Completed"`). | **FAILED** *(test expectation)* | Confirmed `saveGeneratedInvoice` transitions job status to `"Invoice Drafted"`. |
| **2 & 10** | Job creation → Job Card generation → Production tracking → Hindi & English PDF | `testJobCardWorkflowAndPdfReprint` | JobCard generated, saved with `bindingStatus=COMPLETED`, `foldingStatus=IN_PROGRESS`, `actualPrintedQty=1000`; both English & Hindi PDFs > 1 KB generated. | **PASSED** | Full Job Card lifecycle & bilingual PDF verified. |
| **3** | Job / Proforma cancellation after payment | `testCancellationAfterPaymentPreservesHistory` | Proforma invoice `CANCELLED`, job `Cancelled`, financial rows preserved without deletion. | **PASSED** | Mandatory Rule 5 verified. |
| **4** | Partial payment followed by remaining payment | `testPartialThenRemainingPayment` | `750.0` then `1250.0` resulted in `paid_amount = 1250.0` instead of `2000.0`. | **FAILED** (`BUG-004`) | Reproduces `BUG-004` (`registerPayment` overwrites `paid_amount`). |
| **5** | Partial refund and full refund | `testPartialAndFullRefund` | `3000.0` paid → `1000.0` partial refund (`paid_amount=2000.0`, `REFUNDED`) → `2000.0` refund (`paid_amount=0.0`). | **PASSED** | Refund balance math verified. |
| **6 & 7** | Multiple jobs & multiple invoices for one client (isolation) | `testMultipleJobsAndInvoicesIsolation` | Paying `inv1` (`1500.0` → `PAID`) left `inv2` (`2500.0`) untouched (`UNPAID`, `paid_amount=0.0`). | **PASSED** | Cross-invoice isolation verified. |
| **8 & 9** | Supplier creation & Paper procurement linking (Inventory check) | `testSupplierAndPaperProcurement` | `Paper` supplier created & linked to `Paper` costing item (`1800.0` + `1000.0` = `2800.0`). | **PASSED** *(Inventory N/A)* | Supplier & Paper costing supported; Inventory stock & Supplier payment ledger **Not Implemented**. |
| **NEG** | Negative E2E: Draft job without client/title | `testNegativeE2eScenarios` | `JobService.createDraftJob()` did not throw `IllegalStateException`. | **FAILED** (`BUG-001`) | Confirms Mandatory Rules 1–4 gap (`BUG-001`). |

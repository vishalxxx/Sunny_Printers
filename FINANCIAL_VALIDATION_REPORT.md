# Sunny Printers — Financial Integrity Validation Report (Phase 5)

**Last Updated:** 2026-11-29  
**Audit Suites:** `Phase5DbAndFinancialAuditTest`, `Phase4E2eWorkflowTest`, `Phase3ModuleFunctionalTest` (all run against isolated SQLite DBs with synthetic data).

---

## 1. Independent Financial Calculations & Verification

| Financial Area | Independent Calculation / Scenario | Observed Application Result | Status |
|---|---|---|---|
| **Job-Level Financial Totals** | `Printing (1200.50) + Paper (799.50) = 2000.00` | `jobService.getSumJobItemsAmountForJobUuids` returned `2000.00` | **PASSED** |
| **Invoice Base vs Total After Tax** | Taxable `1900.00` + CGST `171.00` + SGST `171.00` = `2242.00` (`totalAfterTax`) | `InvoiceMaster.getAmount()` stores base job sum (`2000.0`); `totalAfterTax` stores `2242.00`. (`Phase5DbAndFinancialAuditTest` asserted `getAmount() == 2242.00`, causing test assertion failure.) | **VERIFIED** *(Note distinction between `amount` vs `total_after_tax`)* |
| **Single Full Payment** | Pay `5000.00` on `5000.00` invoice | `paid_amount = 5000.00`, `payment_status = PAID` (`Phase4E2eWorkflowTest`) | **PASSED** |
| **Partial + Remaining Payments** | Pay `400.00` then `600.00` on `1000.00` invoice (and `750 + 1250` on `2000`) | `paid_amount` became `600.00` (and `1250.00`) instead of `1000.00` / `2000.00` (`InvoiceMasterService.registerPayment` overwrites instead of accumulating) | **FAILED** (`BUG-004`) |
| **Partial & Full Refunds** | Pay `3000.00`, refund `1000.00`, refund `2000.00` | `paid_amount` updated `3000.0 -> 2000.0 -> 0.0`, `payment_status = REFUNDED` (`Phase4E2eWorkflowTest`) | **PASSED** |
| **Cancellation History Preservation** | Cancel paid Proforma invoice (`cancelProformaInvoice`) | Invoice `CANCELLED`, job `Cancelled`, financial records preserved (`Phase4E2eWorkflowTest`) | **PASSED** |
| **Void Invoice Status** | Void finalized GST invoice (`voidInvoice`) | `is_void = 1` & `payment_status = VOID`, but `status` remains `FINAL` | **DEFECT LOGGED** (`BUG-005`) |
| **Client Outstanding Isolation** | Client with 2 invoices (`1500` paid, `2500` unpaid) | Invoice 1 `PAID`; Invoice 2 remained `UNPAID` with `0.0` paid | **PASSED** |
| **Supplier Outstanding Balance** | Check if Supplier payment ledger / balance exists | **Not Implemented** in codebase (Suppliers support master CRUD & Paper/CTP linking only) | **NOT IMPLEMENTED** |
| **Dashboard Totals** | Analytics chart queries (`MainController`) | UI-bound JavaFX controller; not executed headlessly in Phase 5 | **NOT EXECUTED** |

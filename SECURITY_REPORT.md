# Sunny Printers — Security Audit Report (Phase 7)

**Last Updated:** 2026-11-29  
**Methods:** Static codebase scan (`Select-String`) + Supabase migration inspection + Runtime SQLi/validation tests (`Phase7PerfSecRecoveryTest.SEC-01`).

---

## 1. Security Findings & Test Results

| Area | Verification & Evidence | Status | Finding / Risk |
|---|---|---|---|
| **SQL Injection** | Static scan + runtime payload (`' OR '1'='1'; DROP TABLE clients; --`) against `clientRepo.search`, `jobService.searchJobs`, `authService.signIn`. | **PASSED** | Core queries use `PreparedStatement` with `?` parameters; `clients` table remained intact. |
| **Input Validation** | `GSTINValidator.isValid("INVALID_GST") == false`, `PhoneValidator.isValidMobile("123") == false`, `GstinValidationTest` (10/10), `PhoneValidationTest` (7/7). | **PASSED** *(Job rules gap)* | Format validators pass; Job mandatory field validation gaps are tracked in `BUG-001`–`BUG-003`. |
| **Authorization** | `SessionManager` role check in `SupplierService.reviveSupplier`. | **DEFECT** (`BUG-006`) | Non-ADMIN/null session silently no-ops instead of throwing/logging explicit authorization denial; `ProfileSettingsController` password update is UI-only (`// TODO`). |
| **Supabase RLS** | Inspected `supabase/migrations/*.sql`. | **WARNING / NOT ENFORCED IN MIGRATIONS** | `012_invoice_and_payments_uuid_schema.sql` lines 211–212 show `-- ALTER TABLE public.invoice_master ENABLE ROW LEVEL SECURITY;` and `-- CREATE POLICY ... USING (true)` commented out. Live Supabase RLS was not probed (`-Plive` excluded). |
| **Credential Exposure** | Static scan of `src/main/java/`. | **PASSED (with note)** | Supabase URL & `anonKey` are read from `supabase_settings` table / `.env.test` (not hardcoded in Java source). |
| **Sensitive Logging** | `AuthService` / `LoggerService` logs. | **PASSED** | `AuthService` logs `username` and outcome, not plaintext passwords. |
| **File Upload Validation** | `AddJobController` (`*.png`, `*.jpg`, `*.jpeg`, `*.pdf` `FileChooser` extension filters). | **UI FILTER ONLY** | Extension filter enforced at `FileChooser` level; magic-byte inspection is not implemented. |

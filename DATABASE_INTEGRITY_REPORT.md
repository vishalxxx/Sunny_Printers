# Sunny Printers — Database Integrity Audit Report (Phase 5)

**Last Updated:** 2026-11-29  
**Audit Suite:** [Phase5DbAndFinancialAuditTest.java](file:///c:/Users/VishalGoswami/eclipse-workspace/Sunny_Printers/src/test/java/unit/Phase5DbAndFinancialAuditTest.java)  
**Environment:** Isolated SQLite DB (`TestDatabaseHelper.createIsolatedDb`); **zero** production data touched.

---

## 1. Database Integrity Checks

| Check Area | Verification Method | Observed Result | Status |
|---|---|---|---|
| **Local DB Consistency** | `PRAGMA integrity_check` | Returned `"ok"` | **PASSED** |
| **Schema & Sync Parity** | `LocalSchemaVerifier.verifySchema()` | Verified `uuid`, `sync_status`, `sync_version` across `SYNC_TABLES` without error | **PASSED** |
| **Foreign Key Enforcement** | `PRAGMA foreign_keys` & `PRAGMA foreign_key_check` | `foreign_keys = 1`; `foreign_key_check` returned 0 violations | **PASSED** |
| **Journal & Locking Mode** | `PRAGMA journal_mode` + `SQLiteWriteCoordinator` | `wal` mode active; `busy_timeout=15000`; 8-thread concurrent writes passed (`Phase3ModuleFunctionalTest`) | **PASSED** |
| **Transaction & Rollback** | `AtomicDB.runVoid` mid-transaction exception | Rolled back cleanly; `clientRepo.findByUuid(tempUuid)` returned `null` | **PASSED** |
| **Primary Keys & Tables** | `sqlite_master` table count | `>= 25` application tables initialized with `uuid` PKs | **PASSED** |
| **Soft Deletion** | `is_deleted = 1`, `deleted_at` | Soft-deleted clients/suppliers/allocations excluded from active non-admin queries and preserved for sync | **PASSED** |
| **Migrations & Fresh Init** | `DatabaseInitializer.initialize()` + `supabase/migrations/001`–`025` | Fresh DB init logs `no such table: job_items` (`BUG-008`) and omits `printing_items.size` until `JobCardRepository.ensureSchema` runs (`BUG-007`) | **DEFECTS LOGGED** (`BUG-007`, `BUG-008`) |
| **Null / Constraint Guards** | `JobRepository.insertDraftJob` / `insertJob` | `insertDraftJob` triggers raw `SQLITE_CONSTRAINT_FOREIGNKEY` (`BUG-001`); `insertJob` lacks validation (`BUG-002`) | **DEFECTS LOGGED** (`BUG-001`, `BUG-002`) |

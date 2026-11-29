# Sunny Printers — Project Architecture

**Last Updated:** 2026-11-29  
**Application Version:** `6.0.7` (`sunny_group:Sunny_Printers`)  
**Workspace Root:** `c:\Users\VishalGoswami\eclipse-workspace\Sunny_Printers`

---

## 1. Application Architecture

Sunny Printers is an **offline-first Java 17 / JavaFX 23 desktop application** built with Maven (`pom.xml`) for printing press operations, client/supplier management, job costing, job cards, GST/proforma invoicing, payments, and bidirectional cloud synchronization with **Supabase (PostgreSQL / PostgREST)**.

### Layering Overview
| Layer | Package(s) | Responsibility | Count (`.java`) |
|---|---|---|---:|
| **Bootstrap / Entry** | `sunnyprinters`, root (`TestDb.java`) | JavaFX application bootstrap (`Launcher.java`, `Main.java`), release tooling (`ReleaseManager.java`), schema debug (`DebugSchema.java`). | 5 (4 + `TestDb`) |
| **UI / Presentation** | `controller` + `src/main/resources/fxml` | 42 JavaFX controllers bound to 42 FXML views (dashboard, jobs, job cards, clients, suppliers, invoicing, payments, settings, dialogs, loaders). | 42 controllers, 42 FXML |
| **Business / Domain Services** | `service` | Core domain logic (`JobService`, `JobCardService`, `ClientService`, `SupplierService`, `InvoiceMasterService`, `InvoiceGenerationService`, `InvoiceBuilderService`, `SettingsService`, `AuthService`, `LoginService`, `UpdateService`, `LoggerService`, PDF/Excel export services). | 28 |
| **Synchronization Engine** | `service.sync` | Offline-first sync orchestration (`UniversalSyncEngine`, `SyncCoordinator`, `SyncScheduler`, `ConnectivitySyncWatcher`, `RemoteToLocalSync`, `OtherPendingEntitiesSync`, `SyncConflictResolver`, `TemporaryDocumentReconciliation`, `UniversalNumberAllocator`, `UniversalTemporaryNumberEngine`, `PendingSyncCounter`, `SyncStatusManager`). | 15 |
| **Persistence / Repositories** | `repository` | JDBC/SQLite data access objects with soft-delete, `sync_status`, `sync_version`, and `uuid` primary keys (`JobRepository`, `JobCardRepository`, `JobItemRepository`, `PrintingItemRepository`, `PaperItemRepository`, `BindingItemRepository`, `LaminationItemRepository`, `CtpItemRepository`, `ClientRepository`, `SupplierRepository`, `InvoiceMasterRepository`, `PaymentRepository`, `NumberSequenceRepository`, `DocumentNumberMappingRepository`, `TaxMasterRepository`, `HsnSacRepository`, `CompanyDetailsRepository`, `BankDetailsRepository`, `SystemSettingsRepository`, `EmailSettingsRepository`, `SupabaseSettingsRepository`, `UserRepository`). | 22 |
| **Domain Models** | `model` | POJOs/DTOs representing entities and UI rows (`Job`, `JobSummary`, `JobCard`, `JobCardSummary`, `JobItem`, `Printing`, `Paper`, `Binding`, `Lamination`, `CtpPlate`, `Client`, `Supplier`, `Invoice`, `InvoiceMaster`, `InvoiceJob`, `InvoiceLine`, `InvoiceAdjustment`, `InvoiceHistoryRow`, `Payment`, `NumberSequence`, `DocumentNumberMapping`, `MasterDocumentSeries`, `TaxMasterItem`, `HsnSacInfo`, `CompanyDetails`, `BankDetails`, `SystemSettings`, `EmailSettings`, `SupabaseSettings`, `User`, `AppUpdate`, `DashboardJobDTO`, `DownloadItem`, `PrintableLine`). | 34 |
| **Remote API / Supabase** | `api.supabase.*` | PostgREST client (`SupabaseRestClient`), auth (`SupabaseAuthService`, `SupabaseAuthResult`), reachability/health (`SupabaseGate`, `SupabaseReachability`, `SupabaseTablesHealthCheck`), endpoint registry (`SupabaseEndpoints`), and entity APIs (`ClientsSupabaseApi`, `JobsSupabaseApi`, `JobSupabaseSync`, `InvoicesSupabaseApi`, `PaymentsSupabaseApi`, `NumberSequencesSupabaseApi`, `NumberSequenceSupabaseSync`, `UpdatesSupabaseApi`). | 18 |
| **Utilities & Infrastructure** | `utils` | DB connectivity & concurrency (`DBConnection`, `DatabaseInitializer`, `SQLiteWriteCoordinator`, `WriteCoordinatedConnection`, `AtomicDB`, `LocalSchemaVerifier`), UI navigation & dialogs (`NavigationManager`, `BreadcrumbUtil`, `SessionManager`, `PopupUtil`, `DeleteConfirmationDialog`, `Toast`, `LoaderManager`, `ViewportContainer`), validation (`GSTINValidator`, `PhoneValidator`), numbering (`DocumentNumbering`, `NumberSequenceCatalog`). | 46 (+ 2 in `scratch`, + 1 `TestDb`) |

**Total Source Inventory Observed:** `217` main `.java` files, `56` test `.java` files, `42` `.fxml` files.

### Startup & Lifecycle Flow
1. `sunnyprinters.Launcher` invokes `sunnyprinters.Main.main(args)`.
2. `Main.start(Stage)` logs startup diagnostics, loads bundled offline fonts, calls `DBConnection.ensureDatabaseParentDirectory()`, resolves `DBConnection.getUrl()`, and runs `DatabaseDiagnostic.runStartupDiagnostics()` / `DatabaseInitializer.initialize()`.
3. Loads `/fxml/login.fxml` (`760x500` initial stage), attaches close-guard (`MainController.canDiscardChanges()`), and runs non-blocking startup update check via `UpdateService`.
4. After login, `MainController` hosts the persistent shell (top bar with Online/Offline/Pending Sync/Sync Now indicators, left navigation rail, breadcrumb bar, and dynamic center viewport) and starts background sync (`SyncScheduler` every 120s after 10s initial delay + `ConnectivitySyncWatcher`).

---

## 2. Database Architecture

### Local Database (SQLite)
- **Location (Production):** `~/.sunnyprinters/database.db` (`C:\Users\<User>\.sunnyprinters\database.db`)
- **Connection Parameters:** `busy_timeout=15000&journal_mode=WAL`
- **Concurrency & Locking:** `DBConnection.getConnection()` / `getExclusiveConnection()` return a `WriteCoordinatedConnection` backed by `SQLiteWriteCoordinator` and `AtomicDB`, with `PRAGMA foreign_keys = ON` enforced per connection.
- **Test Isolation:** `DBConnection.setTestDatabaseUrl(String)` (ThreadLocal) and `DBConnection.setGlobalTestDatabaseUrl(String)` redirect JDBC connections to isolated test SQLite DBs (e.g., under `target/database_test/` or `database_test/`).
- **Schema & Migrations:** `utils.DatabaseInitializer.initialize()` creates tables idempotently (`CREATE TABLE IF NOT EXISTS ...`), performs legacy integer-PK to UUID upgrades, and runs `ALTER TABLE` column migrations. `utils.LocalSchemaVerifier` validates `SYNC_TABLES` (`clients`, `jobs`, `invoice_master`, `invoice_job_mapping`, `payments`, `payment_allocations`, `bank_details`, `company_details`, `hsn_sac_master`) for `uuid`, `sync_status`, and `sync_version`.

### Local SQLite Tables Observed (29 tables)
| Domain | Tables |
|---|---|
| **Clients & Suppliers** | `clients`, `suppliers` |
| **Jobs & Job Items** | `jobs`, `job_items`, `printing_items`, `paper_items`, `binding_items`, `lamination_items`, `ctp_items`, `job_cancellation_audit` |
| **Invoicing** | `invoice_master`, `invoice_job_mapping`, `invoice_adjustments`, `invoice_additional_charges`, `hsn_sac_master` |
| **Payments** | `payments`, `payment_details`, `payment_allocations` |
| **Numbering** | `number_sequences`, `document_number_mappings` |
| **Sync & Audit** | `sync_conflicts`, `sync_metadata` |
| **Settings & Auth** | `users`, `company_details`, `bank_details`, `system_settings`, `email_settings`, `supabase_settings` |
| **SQLite Internal** | `sqlite_sequence` |

### Sync Metadata Convention
Entity tables carry standard sync columns (`DatabaseInitializer.SYNC_COLUMNS`):
- `uuid` (TEXT PRIMARY KEY)
- `sync_status` (`PENDING`, `SYNCED`, `CONFLICT`, etc.)
- `sync_version` (INTEGER)
- `is_deleted` (INTEGER, `0`/`1` soft-delete)
- `is_active` (INTEGER, `0`/`1`)
- `created_at`, `updated_at`, `synced_at`, `deleted_at`

### Remote Database (Supabase PostgreSQL / PostgREST)
- **Migrations:** 25 SQL migration files in `supabase/migrations/` (`001_schema_mirror_from_sqlite.sql` through `025_add_include_in_invoice_to_job_items.sql`).
- **PostgREST Endpoints (`api.supabase.SupabaseEndpoints`):** `users`, `clients`, `suppliers`, `system_settings`, `email_settings`, `supabase_settings`, `invoice_master`, `invoice_adjustments`, `jobs`, `job_items`, `printing_items`, `paper_items`, `binding_items`, `lamination_items`, `ctp_items`, `payments`, `payment_details`, `payment_allocations`, `invoice_job_mapping`, `bank_details`, `company_details`, `hsn_sac_master`, `number_sequences`, `document_number_mappings`, `invoice_additional_charges`, `app_updates`.

---

## 3. UI Navigation Structure

`MainController` manages screen loading inside the main shell (`dashboard.fxml` / main layout) alongside `NavigationManager` and `BreadcrumbUtil`.

### Primary Modules & FXML Screens
| Module | FXML View(s) | Controller(s) |
|---|---|---|
| **Auth & Shell** | `login.fxml`, `dashboard.fxml`, `global_loader.fxml`, `screen_loader.fxml`, `downloads_popup.fxml`, `progress_dialog.fxml` | `LoginController`, `MainController`, `GlobalLoaderController`, `ScreenLoaderController`, `DownloadsPopupController`, `ProgressDialogController`, `UpdateDialog`, `DownloadProgressDialog` |
| **Clients** | `view_client.fxml`, `client_form.fxml`, `client_profile.fxml`, `client_edit_selection.fxml`, `client_ledger.fxml` | `ViewClientsController`, `ClientFormController`, `ClientProfileController`, `ClientEditSelectionController`, `ClientLedgerController` |
| **Suppliers** | `view_supplier.fxml`, `add_supplier.fxml` | `ViewSuppliersController`, `AddSupplierController` |
| **Jobs & Costing** | `view_job.fxml`, `add_job.fxml`, `edit_job.fxml`, `edit_job_printing.fxml`, `edit_job_paper.fxml`, `edit_job_binding.fxml`, `edit_job_lamination.fxml`, `edit_job_ctp.fxml` | `ViewJobsController`, `AddJobController`, `EditJobController`, `PrintingTabController`, `PaperTabController`, `BindingTabController`, `LaminationTabController`, `CtpTabController` |
| **Job Cards** | `view_job_cards.fxml`, `job_card.fxml` | `ViewJobCardsController`, `JobCardController` |
| **Invoicing** | `view_invoices.fxml`, `generate_invoice.fxml`, `genrate_gst_invoice.fxml`, `invoice_genration.fxml`, `view_invoice_jobs.fxml`, `credit_debit_note.fxml`, `credit_note.fxml`, `debit_note.fxml` | `ViewInvoicesController`, `GenerateInvoiceController`, `GenerateGSTInvoiceController`, `InvoiceGenerationController`, `ViewInvoiceJobsController`, `CreditDebitNoteController`, `CreditNoteController`, `DebitNoteController` |
| **Payments** | `payment_history.fxml`, `record_payment.fxml` | `PaymentHistoryController`, `RecordPaymentController` |
| **Settings & Masters** | `general_settings.fxml`, `company_settings.fxml`, `bank_settings.fxml`, `invoice_settings.fxml`, `tax_master.fxml`, `user_settings.fxml`, `profile_settings.fxml` | `GeneralSettingsController`, `CompanySettingsController`, `BankSettingsController`, `SystemSettingsController`, `TaxMasterController`, `UserManagementController`, `ProfileSettingsController` |

---

## 4. Service, Repository & Sync Relationships

- **Controller → Service → Repository → DBConnection/SQLite:**
  - `AddJobController` / `ViewJobsController` / `EditJobController` → `JobService` & `JobItemService` → `JobRepository`, `JobItemRepository`, `PrintingItemRepository`, `PaperItemRepository`, `BindingItemRepository`, `LaminationItemRepository`, `CtpItemRepository`.
  - `ViewJobCardsController` / `JobCardController` → `JobCardService` & `JobCardPdfService` → `JobCardRepository` (queries `jobs` + item detail tables).
  - `GenerateInvoiceController` / `GenerateGSTInvoiceController` / `ViewInvoicesController` → `InvoiceMasterService`, `InvoiceBuilderService`, `InvoiceGenerationService`, `PdfInvoiceService`, `GstPdfInvoiceService` → `InvoiceMasterRepository`, `JobRepository`, `ClientRepository`, `NumberSequenceRepository`.
  - `RecordPaymentController` / `PaymentHistoryController` → `InvoiceMasterService` / `PaymentRepository` / `ClientRepository`.
  - `ViewClientsController` / `ClientFormController` → `ClientService` → `ClientRepository`.
  - `ViewSuppliersController` / `AddSupplierController` → `SupplierService` → `SupplierRepository`.
- **Sync Flow (`UniversalSyncEngine`):**
  1. Promote `TEMP-*` document numbers (`TemporaryDocumentReconciliation` / `UniversalTemporaryNumberEngine`).
  2. Push `number_sequences` (`NumberSequenceSupabaseSync`).
  3. Push pending entities in FK-safe order: `Client` → `Invoice` → `Job` → `Payment` → `OtherPendingEntitiesSync`.
  4. Pull remote changes (`RemoteToLocalSync`) and handle version/field conflicts (`SyncConflictResolver`).

---

## 5. External Dependencies (`pom.xml` & `target/libs`)

| Dependency | Version | Purpose |
|---|---:|---|
| `org.openjfx:javafx-controls`, `javafx-fxml`, `javafx-graphics` | `23` | Desktop UI & FXML |
| `org.xerial:sqlite-jdbc` | `3.42.0.0` | Embedded SQLite engine |
| `com.github.librepdf:openpdf` | `1.3.39` | Invoice & Job Card PDF generation (note: `pdfbox-3.0.1` / `fontbox-3.0.1` also present in runtime libs) |
| `org.apache.poi:poi-ooxml` | `5.2.5` | Excel export / ledger export |
| `org.knowm.xchart:xchart` | `3.8.8` | Analytics & dashboard charts |
| `com.sun.mail:jakarta.mail` / `jakarta.activation` | `2.0.1` | Email sending |
| `com.google.code.gson:gson` | `2.10.1` | JSON serialization for Supabase REST payloads |
| `org.junit.jupiter:junit-jupiter-api` / `engine` | `5.10.1` | JUnit 5 test framework (`test` scope) |
| `org.openjfx:javafx-maven-plugin` | `0.0.8` | JavaFX Maven launcher (`sunnyprinters.Launcher`) |

---

## 6. Existing Test Infrastructure

**56 test files** under `src/test/java` organized by Maven profiles (`pom.xml`):
- `unit/` (5 files): `GstinValidationTest`, `JobCardTest`, `PhoneValidationTest`, `SeniorQaEndToEndTest`, `SupplierValidationTest`
- `sanity/` (1 file): `DownloadManagerTest`
- `integration/` (21 files): `ConflictResolutionTest`, `CustomerAdvanceLifecycleTest`, `DuplicateSyncTest`, `E2eFlowTest`, `GstInvoiceAuditTest`, `IncrementalPullTest`, `InvoiceJobMappingDuplicateTest`, `InvoiceMappingE2ESyncTest`, `JobCancellationAuditTest`, `MetadataPersistenceAuditTest`, `OfflineRecoveryTest`, `PermanentRecoverySyncTest`, `PushConflictResolutionTest`, `SchemaCacheAuditTest`, `SoftDeleteTest`, `SyncPayloadAuditTest`, `TriggerPullSyncTest`, `UpdateCheckIntegrationTest`, `UuidStrategyAuditTest`, `WatermarkSafetyTest`
- `performance/` (4 files): `ConcurrencyAndRevisionAuditTest`, `ConcurrencyStressTest`, `LargeDatasetTest`, `TargetedConcurrencyAuditTest`
- `chaos/` (1 file): `EnterpriseChaosAndStressSuite`
- `release/` (11 files): `CustomerAcceptanceValidationSuite`, `DisasterRecoveryValidationSuite`, `InstallerAndReleaseVerificationTest`, `LegacyIdentityRepairTest`, `LegacyMappingRepair`, `ProductionAuditSuite1`..`4`, `ProductionConcurrencyAuditTest`, `ProductionRegressionTestSuite`
- `live/` (3 files): `DatabaseResetUtility`, `PostgrestSchemaReloadVerificationTest`, `PushPipelineDebugger`
- `utils/` (11 files): `TestDatabaseHelper`, `TestDatabaseFactory`, `TestDatabaseManager`, `TemporaryDatabaseProvider`, `FakeSupabaseRestClient`, `TestEnvironment`, `MetricsExtractor`, `SchemaAndSyncChecker`, `CleanupUtility`, `ClearAllExceptSettings`, `ClearRemoteDatabase`
- JUnit 5 auto-detected extension registered in `src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension`.

---

## 7. Build and Execution Commands

*(Windows PowerShell: use `;` instead of `&&` and quote `-D` flags containing dots/commas.)*
- **Compile main & tests:** `mvn compile test-compile`
- **Run default tests (`unit,sanity`):** `mvn test`
- **Run unit + sanity + integration via Surefire:** `mvn test "-Dtest.groups=unit,sanity,integration"`
- **Run Failsafe profiles:** `mvn verify -Pintegration`, `mvn verify -Pperformance`, `mvn verify -Pchaos`, `mvn verify -Prelease`, `mvn verify -Plive`
- **Run application:** `mvn javafx:run`

---

## 8. Testing Environment Limitations

1. **Headless / JavaFX UI Testing:** Direct JavaFX UI controller tests require an initialized JavaFX toolkit (`Platform.startup`) and display/windowing context; automated JUnit tests primarily target service, repository, validation, sync, and PDF-generation layers.
2. **Production DB Protection:** Production SQLite resides at `~/.sunnyprinters/database.db`. All automated tests **must** isolate via `TestDatabaseHelper` / `DBConnection.setTestDatabaseUrl(...)` and never mutate production data.
3. **Live Supabase Network Dependency:** `live` tests and real remote sync require network connectivity and valid Supabase credentials (`.env.test`); offline unit/integration suites use `FakeSupabaseRestClient`.
4. **Windows Shell Quoting:** PowerShell parses `-Dprop=a,b` as multiple tokens unless quoted (`"-Dtest.groups=unit,sanity"`).

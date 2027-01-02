# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Flexbox comes from `TwFlexPane` (TailwindFX implements flex and grid as layout
  **panes**; the CSS scanner generates neither). The profile dialogs' action bar was
  the last hand-rolled `justify-content: flex-end` in the app - an empty `Region` with
  `HBox.setHgrow(ALWAYS)` - and is now `TwFlexPane.row().justify(END).gap(10)`.
  `TwFlexPaneLayoutTest` pins the layout on JavaFX 27, since the library targets 17.
- **TailwindFX** (`io.github.yasmramos:tailwindfx-base:0.1.3`) is wired into the build
  and the runtime as the second, weaker style layer. The Maven plugin scans the sources
  in `generate-resources` and writes `css/tailwindfx-generated.css`; `TailwindFx.install`
  adds it to every scene *before* the design system, so the app's tokens keep authority
  over the class names both layers define. It supplies what `utilities.css` lacks -
  `gap-*` is the first use, on four grids that hand-set equal `hgap`/`vgap`.
- `UtilityClassDisciplineTest` fails the build when an FXML `styleClass` is defined by
  neither the app's sheets nor TailwindFX's catalog. JavaFX ignores unknown classes
  silently, so the check is the only thing that catches them.
- **Ayuda** in the sidebar now opens a real page instead of a wall of dead links.
  It used to offer eight hyperlinks - user guide, video tutorials, community forum,
  API reference, bug tracker, a support phone number - and every one of them only
  opened an alert saying "opening ...". Nothing behind them exists. The page now
  reports what a user of an installed app actually needs: version, Java and platform,
  where the database, the backups and the logs live, a one-click diagnostic block for
  support requests (no accounting data in it), and an accordion that says what each
  module does.
- **Copias de Seguridad** in the sidebar now opens a working page instead of
  repainting the status label. "Crear copia ahora" runs the same
  `TenantBackupService` the scheduler uses, the history table lists the tenant's
  dumps (newest first, with date and size), and restore asks for confirmation with
  Cancel as the default button before replacing the current data. The page was a
  mock: the buttons only showed alerts, the history table was never filled and the
  injected service was unused - so the app claimed to back up without doing it.
  It also offered "include logs" and "compress" switches the service cannot honour;
  both are gone, and the destination shown is the path configured in Ajustes de la App.
- The audit trail is readable from the desktop app: the sidebar's system group gains
  **Auditoría**, which opens `audit-logs.fxml` (user/operation/date filters, counters,
  per-entry details). The page and its controller were complete but nothing loaded
  them - no `ViewFactory` method, no button - so the entries the services write were
  invisible. The page also adopts the shared `.page-header` block and drops the inline
  padding that doubled the shell's gutter.
- `MainViewActionsTest` walks every `onAction="#..."` in `main-view.fxml` and fails the
  build when `MainViewController` does not declare it, so a rename cannot ship a rail
  that throws when the window opens. `AuditLogsFxmlTest` pins the audit page contract
  and `AuditLogsViewSmokeTest` loads it against the database.
- System configuration changes are audited: saving the settings screen - or resetting
  to defaults - writes an `AuditLog.OperationType.CONFIG_CHANGE` entry with the user
  and the fields that actually changed. The operation type existed and nothing ever
  wrote it, so the entity data, the backup destination and the session policy left no
  trace. A save with no changes writes nothing, and a broken audit write is logged
  without turning an already-stored configuration into a reported failure.
- **Web UI**: Modern embedded web interface with SvelteKit + Tailwind CSS served via JavaFX WebView
- Initial project setup with JavaFX 17 and Ebean ORM 17
- Core accounting modules: Chart of Accounts, Journal Entries, Periods
- User management with role-based access control
- Third-party management (customers, suppliers, employees)
- Dashboard with key accounting metrics
- Exchange rate management
- H2 database integration for development
- Comprehensive test suite (385+ tests)
- Git hooks for commit validation (Conventional Commits)
- CI/CD pipeline with GitHub Actions
- Multi-company financial statement consolidation (Resolution 340/2004 II.18)
- Date-range filtering in financial statements with POSTED transaction filtering
- Financial reporting module with Balance Sheet, Income Statement, and Trial Balance generation
- Export to PDF and Excel formats (Apache PDFBox, Apache POI)
- PostgreSQL production database support

### Changed
- First run is a **wizard in the main window** instead of two modal dialogs. The
  application used to open `database-setup.fxml` in an undecorated
  `APPLICATION_MODAL` stage, close it, show the splash, and then open
  `first-run-setup.fxml` in a second modal stage - three windows before the user
  could type a password, and the window they configured was not the window they
  then used. Now one wizard owns the window from the start (database -> company ->
  administrator -> summary, with a step rail, back/next and a summary) and
  `App.loadMainApp()` swaps that same stage to the shell, so nothing is opened
  twice. `FirstRunSetupController` and `first-run-setup.fxml` are gone; the
  database step of the wizard and the Settings dialog share `DatabaseChoice` /
  `DatabaseSetupSupport`, so the two screens cannot write different
  configurations. `SetupWizardFxmlSmokeTest` (visual profile) pins the wizard's
  opening state and `DatabaseChoiceTest` the properties it writes.
- System settings are persisted: the screen reads the stored
  `system_configuration` row and "Guardar Cambios" writes it back through
  `SystemConfigService`. It used to show hardcoded demo values (entity name,
  NIF, backup path) and only raise a banner, so the configuration the rest of
  the app reads - payroll rates, receivables accounts, the backup scheduler -
  never changed. The security panel now exposes the real password/session/audit
  settings, the backup panel gained the frequency, the logo path is stored, and
  the valuation combo offers only the methods the service accepts.
- System settings now open as an in-app modal over the shell (`ModernDialog`)
  instead of a separate window, and its header closes that modal. The category
  panel scrolls inside the dialog instead of spilling past the navigation rail.
- Updated .gitignore with comprehensive Java/Maven patterns
- Enhanced documentation structure
- Migrated from generic package structure to modular architecture (`com.econovafx.modules.<module>`)
- Updated test count from 268 to 385+ tests

### Fixed
- The backup and help pages used `font-mono` and `text-muted-foreground`, which no
  sheet defined: the paths and the muted labels fell back to the default ink. Both
  utilities now exist in `utilities.css` and resolve to `-muted-foreground`.
- `.btn` was referenced in 26 FXML files and every controller that builds a button,
  but no sheet ever defined it, so it did nothing. It now carries the geometry the
  variants repeated; the variants still win for what they declare.
- `cash-module-view.fxml` used an undefined `.module-header`; it now uses the shared
  `.page-header`.
- Multi-tenancy works per company instead of writing everything into the master
  database. Six defects added up to that:
  `DatabaseSeeder`'s no-arg constructor took its repositories from
  `DB.getDefault()` (the master server), so `seedTenantData` switched the tenant
  context and then wrote the reference data of every company into the master
  database; `DatabaseConfig.getOrCreateDataSource` opened a pool for a company
  but never created its schema, so the first query on `./db/tenant-<code>`
  failed with "table not found"; the tenant server was only built when the
  master database already had companies, so the first company created by the
  first-run assistant in the same process never got one; its
  `TenantDataSourceProvider` threw "No tenant ID provided" whenever no company
  was selected (startup seeding, login); `TenantContext` was a plain
  `ThreadLocal`, so the workers the UI spawns (table loaders, the exchange-rate
  scheduler, backups) saw no tenant and read the master database; and
  `BusinessUnit.company`, `ExchangeRate.createdByUser` and `Warehouse.manager`
  were JPA relations to rows that live in the master database while the owning
  entity lives in a tenant database. Routing now answers with a sentinel tenant
  id that maps to the master DataSource, a company database is given the entity
  schema the first time it is opened, the selected company is a process-wide
  value with a per-thread override for consolidation, the three relations are
  plain ids, and the master-only repositories (`CompanyRepository`,
  `UserRepository`) take the new `MasterDatabase` bean so a company or a user is
  found whatever company is selected. Closing the pool of a company is no longer
  skipped at shutdown, and a company created from the companies screen now gets
  its own reference data.
- `TenantRoutingIsolationTest` replaces the `@Disabled` `TenantIsolationTest`: it
  drives the real configuration (two companies, two in-memory tenant databases,
  the master one) and checks that each company only sees its own rows, that a new
  company database receives the schema, that work done before a company is
  selected reaches the master database, and that the reference data of a company
  is seeded into its own database. `TenantContextTest` pins the process-wide
  selection and the per-thread override.
- The tenant guard now runs. `@RequiresTenant`, `@RequiresAuthentication`,
  `@RequiresRole` and `@RequiresPermission` were not annotated with Avaje's
  `@Aspect`, and `SecurityModule` published the interceptors as plain
  `MethodInterceptor` beans, so Avaje Inject never created a proxy: the 17
  services carrying `@RequiresTenant` were unguarded, and a call made with no
  company selected silently read and wrote the master database. The annotations
  are aspects now and the module publishes the `AspectProvider<...>` beans the
  generated proxies look up; `TenantGuardTest` pins the proxy, the refusal and
  the pass-through once a company is selected.
- `@Transactional` wraps the company database. The Ebean enhancer does process
  the application classes (they implement `EnhancedTransactional`), but the
  generated scope starts its transaction on `DB.getDefault()`, which was the
  master database - so it committed and rolled back an empty master transaction
  while the company's writes ran outside it. The tenant-aware server now claims
  the Ebean default and the master server no longer does. `CompanyService.save`
  and `delete` drop the annotation instead of pretending: they span the master
  database and a company database, which one transaction cannot cover. Seeding a
  company runs inside `DatabaseConfig.getServer().execute(TxScope.required(), ...)`,
  opened after the tenant switch so it binds to that company's DataSource, and a
  company that fails mid-seed is left with none of its reference data instead of
  half of it. `TenantTransactionTest` covers the rollback, the half-seeded
  company and the enhancement.
- `pom.xml` declared `maven.compiler.release` as 27 while the compiler plugin pins
  `<release>25</release>`; the property was dead and, if the plugin config were ever
  removed, it would ask for a JDK that does not exist here. It now says 25.
- `HelpFxmlTest` pins the page and fails if any of the dead links returns;
  `HelpViewSmokeTest` checks the labels and the diagnostic block carry the running
  environment instead of staying blank.
- `TenantBackupService` gained `backupCurrentTenant(Path)` and `listBackups(Path, Long)`
  overloads, so a configured backup directory is honoured. `BackupSchedulerService`
  used to dump into the default directory and then move the file; it now writes
  straight into the configured one.
- `BackupFxmlTest` pins the page contract and `BackupViewSmokeTest` drives the page
  against a temporary directory (listing, tenant filter, ordering, size and the
  refresh after a backup).
- `SystemConfigService.resetToDefaults()` was a no-op: it returned the stored
  configuration untouched, because `initializeDefaults()` short-circuits when a row
  exists. The reset now overwrites the single configuration row with the defaults.
- Java version consistency across README and pom.xml (Java 17 LTS)
- FinancialStatementService.calculateAccountBalances() now correctly filters by date range
- FinancialReportingService placeholder methods replaced with real implementation
- Documentation links corrected to point to existing files in docs/
- Receivables and payables payment allocations now persist the invoice state, reject
  allocations above the pending balance, and reverse the invoice when a payment is
  unallocated. Partial allocations now set `PARTIALLY_ALLOCATED`.
- Financial statement account-code patterns treat dots as literal characters and only
  `*` as a wildcard; overlapping patterns no longer double-count an account.
- Financial statement consolidation aggregates rows by their explicit row number instead
  of a label hash, so equal labels in different sections stay separate.
- User and company administration was authorized by an `isAdmin()` check inside two
  forms, so the services behind them - and any other caller - could create or delete
  users and companies with no check at all. The rule is now a permission on the
  service method (`USER_CREATE`, `USER_EDIT`, `USER_DELETE`, `COMPANY_DELETE`,
  `COMPANY_EDIT`) and the screens use the same permissions for their buttons, so a
  button and the operation behind it cannot disagree. The unguarded
  "backward compatibility" `UserService` overloads are gone: they reached the
  checked methods through `this`, which never goes through the proxy, so they were a
  way around the guard. `ServiceAuthorizationTest` drives the wired beans as an
  anonymous caller, a viewer, an accountant and an admin.
- The profile screen is `UserService.updateOwnProfile`, which requires
  authentication and refuses any row but the caller's own; it used to call the
  administrative `updateUser`, so splitting them keeps self-service open to every
  role without weakening the administrative path.
- `CompanyService.save` stays unannotated on purpose and says so: the first-run
  assistant creates the first company before any user exists, and a permission
  check there would lock a new installation out of its own setup.
- The tenant-aware Ebean server now checks whether the default slot is free before
  claiming it. Letting the build fail instead registers the server and then leaves
  the JVM with no default at all - every later `@Transactional` call died with
  "The default Database has not been defined" - and the test seam builds it with
  `defaultDatabase(false)` for the same reason.
- Configuring PostgreSQL through the in-app assistant did not make the application
  run on PostgreSQL. The assistant wrote `database.type=postgresql` and the platform
  selection compared against `"postgres"`, so the master pool connected to
  PostgreSQL while Ebean was built with the **H2 platform** - the wrong dialect and
  the wrong DDL. `AppConfig` now normalises the type to `h2`/`postgres` (accepting
  `postgresql`, `pgsql` and `pg`) and everything compares through
  `AppConfig.isPostgresType(...)`.
- Every company was created with an H2 URL (`jdbc:h2:./db/tenants/econova_<code>`)
  regardless of the configured platform, and the tenant pool then trusted that
  stored URL, so a PostgreSQL installation kept all of its accounting data in local
  H2 files while the companies screen showed the H2 URL. `DatabaseConfig.tenantUrl`
  now derives the URL for the configured platform, `CompanyService.save` writes it
  and `openTenantDataSource` opens it, and a stored H2 URL on a PostgreSQL
  installation is treated as stale and repaired.
- The database setup assistant opened on `h2` with H2 defaults even on an
  installation connected to PostgreSQL, so saving it again silently moved the data
  back to a local file. It now loads the configuration in use, keeps the stored
  password when the field is left blank, shows the URL in use and writes the
  canonical `postgres`.
- The help screen reported `app.database.path` (`./db/master`) as the database
  location, a local file a PostgreSQL installation does not use. It shows the
  master URL on PostgreSQL and the data directory on H2.
- `ConfigFileUtil.saveProperties` replaced the external configuration file instead
  of merging into it, so saving the setup assistant dropped every other key an
  operator had put there.

### Deprecated
- Generic directory structure replaced by modular packages
- Transient implementation summaries moved to permanent documentation

## [0.2.0] - 2024-12-15

### Added
- Financial reporting consolidation for multi-tenant environments
- Date-range filtering for all financial statements
- Transaction status filtering (POSTED only)
- ConsolidationService with multi-tenant orchestration
- ConsolidatedStatementResult and ConsolidatedRow models
- 11 new unit tests for financial reporting (100% pass rate)

### Changed
- FinancialStatementService refactored to use TransactionRepository for balance calculations
- FinancialReportingService methods implemented with real transaction-based calculations
- Resolution 340/2004 compliance documentation updated (Requirement II.18 marked COMPLETE)

### Fixed
- Placeholder methods in FinancialReportingService replaced with actual implementations
- Account balance calculation now uses transaction history instead of static Account.getBalance()
- Multi-tenant context management with proper ThreadLocal cleanup

## [0.1.0] - 2024-08-12

### Added
- Initial release
- Basic accounting functionality
- Chart of accounts management
- Journal entry creation and validation
- Period control (open/close)
- User authentication and authorization
- Third-party registry
- Basic reporting capabilities

---

## Version History

### Versioning Scheme
- **MAJOR.MINOR.PATCH** (e.g., 1.0.0)
- MAJOR: Breaking changes
- MINOR: New features (backward compatible)
- PATCH: Bug fixes (backward compatible)

### Release Notes Template

```markdown
## [X.Y.Z] - YYYY-MM-DD

### Added
- New features

### Changed
- Changes in existing functionality

### Deprecated
- Soon-to-be removed features

### Removed
- Removed features

### Fixed
- Bug fixes

### Security
- Security improvements
```

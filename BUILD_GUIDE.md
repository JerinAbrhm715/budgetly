# Budgetly: Build Guide (Phase by Phase)

A native Windows expense and budget tracker built with **Java 21, JavaFX, Maven, SQLite**, plus OpenPDF / Apache POI for reports.

**How to use this guide:** build one phase at a time. Finish the "Done when" checklist before moving on. Each phase lists what you will learn, so you understand the code instead of just pasting it.

---

## Prerequisites

| Tool | Version | Check with |
|---|---|---|
| JDK | 21 or newer | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| IDE | IntelliJ IDEA (recommended) or VS Code | n/a |
| WiX Toolset | 3.x (Phase 5 only, for `.exe`/`.msi`) | `candle -?` |

---

## Architecture Rules (apply to every phase)

```
controller  →  service  →  dao  →  db (DatabaseManager)
   (UI)       (business)   (SQL)     (connections)
```

1. A layer only calls the layer directly below it.
2. Controllers never contain SQL. DAOs never import JavaFX.
3. Money is always an integer in minor units (paise/cents): `1250` means 12.50.
4. Dates are ISO text (`2026-11-30`); months are keys like `2026-11`.
5. Any change touching more than one table runs inside `DatabaseManager.inTransaction(...)`.
6. Never run database calls on the JavaFX Application Thread (use `Task` / `CompletableFuture`).

---

## Phase 1: Project Architecture and SQLite Schema  ✅ (done)

**Goal:** a project that builds, opens a window, and creates its own database.

**Deliverables**
- `pom.xml` (JavaFX, sqlite-jdbc, ControlsFX, Ikonli, OpenPDF, POI, commons-csv)
- Packages: `model`, `dao`, `service`, `controller`, `util`, `db`
- `schema.sql`, `seed.sql`, `DatabaseManager.java`, `AppPaths.java`, `Launcher.java`, `App.java`

**You learn**
- Why money is stored as integers
- Why `Launcher` must not extend `Application`
- SQLite pragmas: `foreign_keys`, WAL, `busy_timeout`
- Schema versioning with `PRAGMA user_version`
- Transactions and why they matter

**Done when**
- [ ] `mvn javafx:run` opens a window
- [ ] Window shows schema version `1` and `16` seeded categories
- [ ] `budgetly.db` exists in `%APPDATA%\Budgetly\`

---

## Phase 2: Core Backend Services and Ledger Logic  ✅ (done)

**Goal:** all business logic works and is testable *without any UI*.

**Deliverables**
- **Models** (Java `record`s): `Transaction`, `Category`, `Person`, `LedgerEntry`, `LedgerSettlement`, `ReservedExpense`, `Budget`, `RecurringRule`
- **Money utility:** `Money` helper to convert `"12.50"` ↔ `1250` and format by locale (₹ / en-IN)
- **DAOs:** one per aggregate, using `PreparedStatement` only (never string concatenation)
- **Services**
  - `TransactionService`: add / edit / delete / search & filter
  - `LedgerService`: create IOU, record partial settlement, auto-update status `OPEN → PARTIAL → SETTLED`, reject over-settlement
  - `ReservedExpenseService`: reserve, mark as spent (creates a real transaction), cancel
  - `BalanceService`: Total Balance and Safe-to-Spend
  - `RecurringService`: generate due transactions on app start
- **Unit tests** (JUnit 5) using a temporary SQLite file

**Key formulas**
```
Total Balance  = opening_balance + Σ income − Σ expenses
                 + Σ receivable collections − Σ payable repayments
Safe-to-Spend  = Total Balance − Σ ACTIVE reserved − Σ payables remaining
```

**You learn**
- JDBC patterns: try-with-resources, `PreparedStatement`, mapping `ResultSet` to records
- Atomic multi-step operations with `inTransaction`
- Writing business rules as testable service code
- Why derived values (remaining debt) are computed, not stored

**Done when**
- [ ] Tests pass: partial settlement leaves `PARTIAL`, final settlement sets `SETTLED`, over-payment throws
- [ ] Reserving ₹5,000 lowers Safe-to-Spend by ₹5,000 but not Total Balance
- [ ] Marking a reservation as spent moves it out of "reserved" and into expenses with no double-counting

---

## Phase 3: JavaFX Shell, Theme Engine and Animations  ✅ (done)

**Goal:** a good-looking, navigable app skeleton with live theming.

**Deliverables**
- Main layout: `BorderPane` with a collapsible sidebar, top KPI cards (Total / Safe-to-Spend / Owed to me / I owe), and a content area
- `ViewRouter` utility: cross-fade between views (`FadeTransition`)
- **Theme engine**
  - `css/base.css` uses only variables (`-fx-bg`, `-fx-surface`, `-fx-accent`, `-fx-text`, ...)
  - `css/theme-dark-obsidian.css`, `theme-minimal-light.css`, `theme-midnight-emerald.css` each define the variables
  - `ThemeManager` swaps the stylesheet and saves the choice to `app_setting`
  - Custom accent/background colour picker that sets variables live via inline style on the root node
- `AnimationUtil`: fade-in, slide-in, hover lift, animated progress bar, number count-up
- Tabular numbers: bundle a font with tabular figures (e.g. Inter or JetBrains Mono) and load it with `Font.loadFont`

> **Note:** JavaFX CSS is *not* web CSS. It has no `font-variant-numeric` and no `var()`. Theming works through **looked-up colours** (`-fx-accent: #4CD6A0;` defined on `.root`, then referenced as `-fx-background-color: -fx-accent;`). Tabular digits come from the font choice.

**You learn**
- FXML vs. code-built views, and the controller lifecycle
- JavaFX CSS: looked-up colours, style classes, pseudo-classes
- Transitions and `Timeline`
- Keeping UI responsive with background `Task`s

**Done when**
- [ ] Sidebar collapses and expands smoothly
- [ ] Switching theme changes the whole app instantly, and persists after restart
- [ ] KPI cards show real numbers from `BalanceService`
- [ ] Quick-add dialog (keyboard shortcut) saves an expense

---

## Phase 4: Dashboard, Analytics and Month-over-Month Comparison  ✅ (done)

**Goal:** turn the data into insight.

**Deliverables**
- Dashboard: spending-by-category (`PieChart`), income vs. expense trend (`LineChart`/`BarChart`), recent transactions table
- **Ledger screen** (IOUs, partial payments, overdue highlighting) and **Planned screen** (reserve / mark spent / cancel), using the Phase 2 services
- Budget screen: per-category limit, progress bars with colour states (normal / warning at `alert_at_pct` / over limit), overspending alert banner
- `ArchiveService`
  - Completed months are frozen into `month_archive` + `month_archive_category`; the current month is always computed live
  - **Edit policy:** database triggers (migration V3) delete the archive of any month whose data changes, plus all later months (closing balances cascade). Missing archives are rebuilt automatically on the next read
- `RecurringService`: rules that create transactions automatically, including missed ones
- Comparison view: pick two or more months, show grouped bar chart and a variance table

```
variance % = (current − previous) / previous × 100     (guard against previous = 0)
```

- Transactions screen: search and filter by date range, category, person, payment method

**You learn**
- Aggregation SQL (`GROUP BY`, `SUM`, `strftime('%Y-%m', txn_date)`)
- JavaFX chart customization via CSS
- Snapshot vs. live data tradeoffs
- `TableView` with filtering and sorting (`FilteredList`, `SortedList`)

**Done when**
- [ ] Charts update after adding a transaction
- [ ] Budget bar turns red when a category passes its limit
- [ ] Two months can be compared side by side with correct variance %
- [ ] Past months appear in history even if later edits are made to live data (decide and document your edit policy for archived months)

---

## Phase 5: Reports and Windows Packaging  ✅ (done)

**Goal:** export data and ship a standalone Windows installer.

**Deliverables**
- `ReportService` gathers one `ReportData` object, so every format shows identical numbers
  (opening + income - spending + collected - repaid = closing, verified by tests)
- Writers in `com.budgetly.report`: `PdfReportWriter` (OpenPDF), `ExcelReportWriter` (Apache POI), `CsvReportWriter` (commons-csv)
- **Reports** screen: period presets (this/last month, last 3 months, this year, custom), live preview, three export buttons, "Open file"
- App icon (`packaging/budgetly.ico`, window icon in `resources/icons`)
- `maven-shade-plugin` builds one self-contained jar; `packaging/package-windows.ps1` runs `jpackage`

**Build the app**
```powershell
.\packaging\package-windows.ps1                 # app-image: a folder with Budgetly.exe (needs only the JDK)
.\packaging\package-windows.ps1 -Type exe       # installer (also needs WiX Toolset 3.x on PATH)
```

**You learn**
- Generating PDFs and spreadsheets programmatically; why fonts must be embedded for the rupee sign
- CSV byte-order marks and formula-injection protection
- Fat jars, merged `META-INF/services` files, and the `Launcher` trick
- `jpackage`: private runtime, `--add-modules`, upgrade UUIDs

**Done when**
- [ ] A report PDF's numbers match the Reports preview
- [ ] The CSV opens in Excel with correct symbols and the rupee amounts sum correctly
- [ ] `Budgetly.exe` from the app-image runs on a PC with **no Java installed**
- [ ] The installer adds a Start-menu entry and a desktop shortcut, and uninstalling removes them

---

## Suggested Extras (after Phase 5)

- Automatic database backup (copy `budgetly.db` to a chosen folder on exit)
- Import from bank CSV
- App lock (PIN)
- Multi-currency support
- Charts for debts due in the next 30 days

---

## Working Method for Each Phase

1. **Read** the goal and "You learn" list.
2. **Ask** for the code for that phase only.
3. **Type or paste** the files into your project, and read the explanations.
4. **Run it** and tick the "Done when" checklist.
5. **Fix** any errors before starting the next phase (paste the full stack trace when asking for help).
6. **Commit** to Git at the end of every phase: `git commit -m "Phase N complete"`.

## Troubleshooting Quick Reference

| Symptom | Likely cause |
|---|---|
| "JavaFX runtime components are missing" | Started from a class that extends `Application`; use `Launcher` |
| `SQLITE_BUSY` | Long-running connection left open; close with try-with-resources |
| Foreign key violations not raised | Connection opened without `enforceForeignKeys(true)` |
| UI freezes while loading | Database call on the JavaFX thread; move to a `Task` |
| Theme change does nothing | Stylesheet not removed/added on the `Scene`, or CSS variable name typo |
| `.exe` build fails | WiX Toolset not installed or not on `PATH` |

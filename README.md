# Budgetly

A native Windows **expense and budget tracker** built with **Java 21, JavaFX and SQLite**.
Everything runs offline on your PC and your data stays in a single local database file.

Besides income and spending, Budgetly tracks **money you owe** and **money owed to you**, lets you **reserve money for planned expenses**, and shows a **Safe-to-Spend** balance so you don't accidentally spend funds that are already spoken for.

<!--
Add screenshots after you take them (put the files in docs/screenshots/):

![Dashboard](docs/screenshots/dashboard.png)
![Budgets](docs/screenshots/budgets.png)
![Reports](docs/screenshots/reports.png)
-->

## Features

**Cash flow and ledger**
- Income and expense tracking with categories, dates and notes
- **Payables and receivables**: track who you owe and who owes you, with due dates, **partial payments**, history and undo
- Debt repayments and collections change your balance but are kept out of spending and income totals
- **Recurring transactions** (daily, weekly, monthly, yearly), including catch-up for occurrences missed while the app was closed

**Planning and protection**
- **Reserved / planned expenses** that lock money away without touching your total balance
- **Safe-to-Spend** = Total Balance − reserved money − debts you still owe
- **Category budgets** with animated progress bars, a warning threshold and an overspending banner

**Insight**
- Dashboard with a spending breakdown, a 6-month income vs spending trend, recent activity and an attention list
- **Monthly archives**: every completed month is frozen automatically (income, spending, closing balance, category totals)
- **Month-over-month comparison** with variance percentages, a grouped bar chart and a category table

**Reports**
- Export any period (this month, last month, last 3 months, this year or a custom range) as
  - **PDF**: formatted summary with category share bars and a full transaction list
  - **Excel**: Summary, Spending, Income and Transactions sheets with real numeric cells
  - **CSV**: plain signed-amount transaction list (UTF-8, opens correctly in Excel)

**Interface**
- Collapsible sidebar, smooth view transitions, count-up numbers, hover effects
- Three built-in themes (**Dark Obsidian**, **Minimal Light**, **Midnight Emerald**) plus a custom accent and background colour picker that is remembered between runs
- Keyboard shortcuts: `Ctrl+N` quick-add transaction, `Ctrl+B` toggle sidebar, `Esc` close dialogs

## Tech stack

| Area | Technology |
|---|---|
| Language / UI | Java 21, JavaFX 21 (code-built views, CSS theming) |
| Database | SQLite via `sqlite-jdbc` (WAL mode, foreign keys, triggers, versioned migrations) |
| Reports | OpenPDF, Apache POI, Apache Commons CSV |
| Icons | Ikonli (Font Awesome 5) |
| Build | Maven (`maven-shade-plugin` for a single runnable jar) |
| Packaging | `jpackage` (standalone Windows app with its own Java runtime) |
| Tests | JUnit 5 (55 tests against a real temporary SQLite database) |

## Getting started

### Requirements
- **JDK 21+** (a full JDK, not just a JRE)
- **Maven 3.9+**
- Windows 10/11 (the app is developed and packaged for Windows)

### Run from source
```powershell
git clone https://github.com/<your-username>/budgetly.git
cd budgetly
mvn javafx:run
```

### Run the tests
```powershell
mvn clean test
```

### Build a standalone Windows app
This produces a folder containing `Budgetly.exe` with its own bundled Java runtime, so it runs on PCs that have no Java installed.

```powershell
.\packaging\package-windows.ps1
```

The result is in `target\installer\Budgetly\Budgetly.exe`.

Optionally, build a double-click installer (requires [WiX Toolset 3.x](https://github.com/wixtoolset/wix3/releases) on your `PATH`):

```powershell
.\packaging\package-windows.ps1 -Type exe
```

> Tip: keep the project in a normal folder such as `C:\dev\budgetly`. Folders synced by OneDrive can lock Maven's `target` directory and cause build errors.

## Where your data lives

Budgetly stores everything in one SQLite file:

```
%APPDATA%\Budgetly\budgetly.db
```

Copy that file to back up your data. Delete it to start fresh. Nothing is sent over the network.

## Project structure

```
src/main/java/com/budgetly
├── model/        immutable records and enums (Txn, LedgerEntry, BudgetStatus, ReportData, ...)
├── dao/          all SQL; every method takes a Connection so services control transactions
├── service/      business rules (ledger, balances, budgets, recurring, archive, analytics, reports)
├── report/       PDF, Excel and CSV writers
├── theme/        theme manager (JavaFX CSS looked-up colours)
├── ui/           main window, sidebar, router, dialogs and the views in ui/view
├── util/         Money, animations, background-thread helper
└── db/           DatabaseManager (connections, schema versioning, migrations)

src/main/resources
├── db/           schema.sql, seed.sql and migration/V2.sql, V3.sql, ...
├── css/          base.css plus one file per theme
└── icons/

packaging/        jpackage script and app icon
```

## Design notes

- **Layering:** `ui → service → dao → db`. Each layer talks only to the one below it, and the UI never contains SQL.
- **Money is stored as integers** (minor units such as paise), never floating point, so totals are always exact.
- **Schema versions** use SQLite's `PRAGMA user_version`. The baseline is `schema.sql` and every later change is a numbered migration, so fresh installs and upgraded databases end up identical.
- **Archives can't go stale:** database triggers delete any month archive whose data changes (and all later months, because closing balances cascade). Missing archives are rebuilt automatically when next needed.
- **Derived values aren't stored:** remaining debt is computed from settlement rows, so it can never drift out of sync.
- **Responsive UI:** database reads run on background threads and results return to the JavaFX thread. Views refresh themselves through one observable "data changed" counter.
- **Theming:** JavaFX CSS has no `var()`, so themes define named colours on `.root` and `base.css` uses only those names. Custom colours are an inline style that overrides them.

## Known limitations

- Windows only (packaging and PDF fonts target Windows)
- A single currency (INR, ₹ formatting)
- One budget limit per category, applied to every month
- No payment-method field in the quick-add form yet
- Single user, no sync between devices

## Roadmap ideas

- Automatic database backup on exit
- Import transactions from bank CSV files
- PIN lock
- Multi-currency support
- Bundled font for identical number rendering on every PC

## License

Choose a license before publishing, for example [MIT](https://choosealicense.com/licenses/mit/), and add a `LICENSE` file to the repository root.

-- =====================================================================
-- Budgetly schema, version 1
-- Conventions:
--   * Money is stored as INTEGER minor units (paise/cents). 12.50 -> 1250.
--   * Dates are TEXT in ISO format: 'YYYY-MM-DD'. Month keys: 'YYYY-MM'.
--   * Timestamps are TEXT from datetime('now') (UTC).
--   * Foreign keys are enforced (DatabaseManager turns the pragma on).
-- =====================================================================

-- ---------- Settings (key/value: theme, currency, opening balance...) ----------
CREATE TABLE IF NOT EXISTS app_setting (
    key     TEXT PRIMARY KEY,
    value   TEXT NOT NULL
);

-- ---------- Lookup tables ----------
CREATE TABLE IF NOT EXISTS category (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL,
    kind         TEXT    NOT NULL CHECK (kind IN ('EXPENSE','INCOME')),
    color_hex    TEXT    NOT NULL DEFAULT '#6C8EF5',
    icon_code    TEXT,
    is_archived  INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0,1)),
    UNIQUE (name, kind)
);

CREATE TABLE IF NOT EXISTS payment_method (
    id    INTEGER PRIMARY KEY AUTOINCREMENT,
    name  TEXT NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS person (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT NOT NULL UNIQUE,
    phone       TEXT,
    note        TEXT,
    created_at  TEXT NOT NULL DEFAULT (datetime('now'))
);

-- ---------- Recurring rules (templates that generate txn rows) ----------
CREATE TABLE IF NOT EXISTS recurring_rule (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    kind               TEXT    NOT NULL CHECK (kind IN ('EXPENSE','INCOME')),
    amount_minor       INTEGER NOT NULL CHECK (amount_minor > 0),
    category_id        INTEGER NOT NULL REFERENCES category(id),
    payment_method_id  INTEGER REFERENCES payment_method(id),
    note               TEXT,
    frequency          TEXT    NOT NULL CHECK (frequency IN ('DAILY','WEEKLY','MONTHLY','YEARLY')),
    start_date         TEXT    NOT NULL,
    end_date           TEXT,
    next_due_date      TEXT    NOT NULL,
    is_active          INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0,1))
);

-- ---------- Core ledger: money spent / money received ----------
CREATE TABLE IF NOT EXISTS txn (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    kind               TEXT    NOT NULL CHECK (kind IN ('EXPENSE','INCOME')),
    amount_minor       INTEGER NOT NULL CHECK (amount_minor > 0),
    category_id        INTEGER NOT NULL REFERENCES category(id),
    payment_method_id  INTEGER REFERENCES payment_method(id),
    txn_date           TEXT    NOT NULL,
    note               TEXT,
    recurring_rule_id  INTEGER REFERENCES recurring_rule(id) ON DELETE SET NULL,
    created_at         TEXT    NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_txn_date          ON txn(txn_date);
CREATE INDEX IF NOT EXISTS idx_txn_category_date ON txn(category_id, txn_date);

-- ---------- IOUs: payables (I owe) and receivables (they owe me) ----------
CREATE TABLE IF NOT EXISTS ledger_entry (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    direction        TEXT    NOT NULL CHECK (direction IN ('PAYABLE','RECEIVABLE')),
    person_id        INTEGER NOT NULL REFERENCES person(id),
    principal_minor  INTEGER NOT NULL CHECK (principal_minor > 0),
    created_on       TEXT    NOT NULL,
    due_date         TEXT,
    note             TEXT,
    status           TEXT    NOT NULL DEFAULT 'OPEN'
                             CHECK (status IN ('OPEN','PARTIAL','SETTLED','CANCELLED'))
);
CREATE INDEX IF NOT EXISTS idx_ledger_status ON ledger_entry(status, direction);

-- Each partial repayment/collection is its own row (full audit trail).
CREATE TABLE IF NOT EXISTS ledger_settlement (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    ledger_entry_id  INTEGER NOT NULL REFERENCES ledger_entry(id) ON DELETE CASCADE,
    amount_minor     INTEGER NOT NULL CHECK (amount_minor > 0),
    settled_on       TEXT    NOT NULL,
    note             TEXT
);
CREATE INDEX IF NOT EXISTS idx_settlement_entry ON ledger_settlement(ledger_entry_id);

-- ---------- Protected funds: planned / reserved future spending ----------
CREATE TABLE IF NOT EXISTS reserved_expense (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    title          TEXT    NOT NULL,
    amount_minor   INTEGER NOT NULL CHECK (amount_minor > 0),
    planned_date   TEXT,
    category_id    INTEGER REFERENCES category(id),
    note           TEXT,
    status         TEXT    NOT NULL DEFAULT 'ACTIVE'
                           CHECK (status IN ('ACTIVE','SPENT','CANCELLED')),
    spent_txn_id   INTEGER REFERENCES txn(id) ON DELETE SET NULL,
    created_at     TEXT    NOT NULL DEFAULT (datetime('now'))
);

-- ---------- Budgets: one monthly limit per expense category ----------
CREATE TABLE IF NOT EXISTS budget (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    category_id   INTEGER NOT NULL UNIQUE REFERENCES category(id) ON DELETE CASCADE,
    limit_minor   INTEGER NOT NULL CHECK (limit_minor > 0),
    alert_at_pct  INTEGER NOT NULL DEFAULT 80 CHECK (alert_at_pct BETWEEN 1 AND 100)
);

-- ---------- Monthly archives (frozen snapshots for fast history/comparison) ----------
CREATE TABLE IF NOT EXISTS month_archive (
    month_key              TEXT PRIMARY KEY,
    total_income_minor     INTEGER NOT NULL,
    total_expense_minor    INTEGER NOT NULL,
    net_savings_minor      INTEGER NOT NULL,
    closing_balance_minor  INTEGER NOT NULL,
    archived_at            TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS month_archive_category (
    month_key     TEXT    NOT NULL REFERENCES month_archive(month_key) ON DELETE CASCADE,
    category_id   INTEGER NOT NULL REFERENCES category(id),
    kind          TEXT    NOT NULL CHECK (kind IN ('EXPENSE','INCOME')),
    total_minor   INTEGER NOT NULL,
    PRIMARY KEY (month_key, category_id)
);

-- ---------- Views: derived numbers live in SQL so they can never drift ----------
CREATE VIEW IF NOT EXISTS v_ledger_balance AS
SELECT  e.id,
        e.direction,
        e.person_id,
        e.principal_minor,
        COALESCE(SUM(s.amount_minor), 0)                      AS settled_minor,
        e.principal_minor - COALESCE(SUM(s.amount_minor), 0)  AS remaining_minor,
        e.due_date,
        e.status
FROM    ledger_entry e
LEFT JOIN ledger_settlement s ON s.ledger_entry_id = e.id
GROUP BY e.id;

-- V2: debt repayments/collections become real transactions.
-- System categories are protected (users can't pick them manually) and can be
-- excluded from "spending" charts.
ALTER TABLE category ADD COLUMN is_system INTEGER NOT NULL DEFAULT 0;
ALTER TABLE ledger_settlement ADD COLUMN txn_id INTEGER REFERENCES txn(id) ON DELETE SET NULL;

INSERT OR IGNORE INTO category (name, kind, color_hex, icon_code, is_system) VALUES
 ('Debt Repayment', 'EXPENSE', '#9AA0A6', 'fas-hand-holding-usd', 1),
 ('Debt Collection', 'INCOME',  '#9AA0A6', 'fas-hand-holding-usd', 1);

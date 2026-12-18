-- V3: keep month archives honest.
-- An archive is a snapshot of a completed month. If anything that feeds it changes,
-- delete that month's archive and every LATER one (closing balances cascade forward).
-- The app rebuilds missing archives automatically the next time it needs them.
CREATE TRIGGER IF NOT EXISTS trg_txn_archive_insert AFTER INSERT ON txn
BEGIN
    DELETE FROM month_archive WHERE month_key >= strftime('%Y-%m', NEW.txn_date);
END;

CREATE TRIGGER IF NOT EXISTS trg_txn_archive_update AFTER UPDATE ON txn
BEGIN
    DELETE FROM month_archive WHERE month_key >= strftime('%Y-%m', MIN(OLD.txn_date, NEW.txn_date));
END;

CREATE TRIGGER IF NOT EXISTS trg_txn_archive_delete AFTER DELETE ON txn
BEGIN
    DELETE FROM month_archive WHERE month_key >= strftime('%Y-%m', OLD.txn_date);
END;

CREATE TRIGGER IF NOT EXISTS trg_opening_balance_archive AFTER UPDATE ON app_setting
WHEN NEW.key = 'opening_balance_minor'
BEGIN
    DELETE FROM month_archive;
END;

-- Retire the old test fixture on databases that previously ran this repeatable migration.
DROP TRIGGER IF EXISTS fail_credit ON accounts;
DROP FUNCTION IF EXISTS simulate_credit_failure();

-- Loaded only by the integration test classpath. Fail during the second balance update.
DO $$
BEGIN
    IF current_schema() <> 'genreal_test' THEN RAISE EXCEPTION 'Expected test schema'; END IF;
END $$;

CREATE OR REPLACE FUNCTION simulate_credit_failure() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    -- Force a retryable error after the debit to prove the whole posting rolls back.
    IF NEW.balance > OLD.balance AND EXISTS (
        SELECT 1 FROM transactions WHERE destination_id=NEW.id AND request_key='fail-credit'
    ) THEN
        RAISE EXCEPTION 'Simulated lock failure' USING ERRCODE = '55P03';
    END IF;
    RETURN NEW;
END $$;
CREATE OR REPLACE TRIGGER fail_credit BEFORE UPDATE OF balance ON accounts
    FOR EACH ROW EXECUTE FUNCTION simulate_credit_failure();

CREATE TABLE customers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email text NOT NULL UNIQUE,
    display_name text NOT NULL,
    password_hash text NOT NULL,
    role text NOT NULL DEFAULT 'CUSTOMER' CHECK (role IN ('CUSTOMER','ADMIN')),
    status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE refresh_tokens (
    token_hash text PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES customers,
    family_id uuid NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);
CREATE INDEX refresh_owner ON refresh_tokens(customer_id, family_id);

CREATE TABLE accounts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid REFERENCES customers,
    account_number text NOT NULL UNIQUE,
    type text NOT NULL CHECK (type IN ('SAVINGS','CURRENT','CLEARING')),
    currency text NOT NULL DEFAULT 'INR' CHECK (currency = 'INR'),
    status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','FROZEN','CLOSED')),
    balance numeric(19,2) NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK ((customer_id IS NULL) = (type = 'CLEARING')),
    CHECK (customer_id IS NULL OR balance >= 0),
    CHECK (status <> 'CLOSED' OR balance = 0)
);
CREATE UNIQUE INDEX one_clearing ON accounts(currency) WHERE type = 'CLEARING';
CREATE INDEX owned_accounts ON accounts(customer_id,created_at DESC,id DESC);
INSERT INTO accounts(account_number,type) VALUES ('INTERNAL','CLEARING');

CREATE TABLE transactions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    initiated_by uuid NOT NULL REFERENCES customers,
    request_key varchar(128) NOT NULL,
    request_hash text NOT NULL,
    type text NOT NULL CHECK (type IN ('DEPOSIT','WITHDRAWAL','TRANSFER')),
    amount numeric(19,2) NOT NULL CHECK (amount > 0),
    source_id uuid NOT NULL REFERENCES accounts,
    destination_id uuid NOT NULL REFERENCES accounts,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (source_id <> destination_id),
    UNIQUE (initiated_by,request_key)
);
CREATE INDEX transaction_source ON transactions(source_id);
CREATE INDEX transaction_destination ON transactions(destination_id);

CREATE TABLE ledger_entries (
    transaction_id uuid NOT NULL REFERENCES transactions,
    account_id uuid NOT NULL REFERENCES accounts,
    signed_amount numeric(19,2) NOT NULL CHECK (signed_amount <> 0),
    balance_after numeric(19,2) NOT NULL,
    created_at timestamptz NOT NULL,
    PRIMARY KEY(transaction_id,account_id)
);
CREATE INDEX statement_order ON ledger_entries(account_id,created_at DESC,transaction_id DESC);

-- Only the posting trigger can change balances or create ledger entries.
CREATE FUNCTION post_transaction() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, ${flyway:defaultSchema}, pg_temp AS $$
DECLARE
    src accounts%ROWTYPE;
    dst accounts%ROWTYPE;
BEGIN
    PERFORM id FROM accounts WHERE id IN (NEW.source_id,NEW.destination_id) ORDER BY id FOR UPDATE;
    SELECT * INTO STRICT src FROM accounts WHERE id = NEW.source_id;
    SELECT * INTO STRICT dst FROM accounts WHERE id = NEW.destination_id;
    IF src.status <> 'ACTIVE' OR dst.status <> 'ACTIVE'
       OR (src.type = 'CLEARING') <> (NEW.type = 'DEPOSIT')
       OR (dst.type = 'CLEARING') <> (NEW.type = 'WITHDRAWAL')
       OR COALESCE(src.customer_id,dst.customer_id) IS DISTINCT FROM NEW.initiated_by THEN
        RAISE EXCEPTION 'Invalid posting' USING ERRCODE = '23514';
    END IF;
    UPDATE accounts SET balance = balance - NEW.amount WHERE id = src.id;
    UPDATE accounts SET balance = balance + NEW.amount WHERE id = dst.id;
    INSERT INTO ledger_entries VALUES
        (NEW.id,src.id,-NEW.amount,src.balance - NEW.amount,NEW.created_at),
        (NEW.id,dst.id, NEW.amount,dst.balance + NEW.amount,NEW.created_at);
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION post_transaction() FROM PUBLIC;
CREATE TRIGGER post_after_insert AFTER INSERT ON transactions
    FOR EACH ROW EXECUTE FUNCTION post_transaction();

CREATE TABLE audit_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id uuid REFERENCES customers,
    event_type text NOT NULL,
    resource_id uuid,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX audit_order ON audit_events(created_at DESC,id DESC);

GRANT SELECT ON customers,accounts,transactions,ledger_entries,refresh_tokens,audit_events TO genreal_app;
GRANT INSERT (email,display_name,password_hash), UPDATE (status) ON customers TO genreal_app;
GRANT INSERT (customer_id,account_number,type), UPDATE (status) ON accounts TO genreal_app;
GRANT INSERT (initiated_by,request_key,request_hash,type,amount,source_id,destination_id) ON transactions TO genreal_app;
GRANT INSERT, UPDATE (revoked_at) ON refresh_tokens TO genreal_app;
GRANT INSERT ON audit_events TO genreal_app;

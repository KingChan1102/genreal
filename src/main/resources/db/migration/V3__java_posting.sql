-- PostingService now writes both balances and the two ledger entries.
DROP TRIGGER post_after_insert ON transactions;
DROP FUNCTION post_transaction();

GRANT UPDATE (balance) ON accounts TO genreal_app;
GRANT INSERT (created_at) ON transactions TO genreal_app;
GRANT INSERT (transaction_id, account_id, signed_amount, balance_after, created_at)
    ON ledger_entries TO genreal_app;

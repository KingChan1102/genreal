# PostgreSQL storage

The [Flyway migration](../src/main/resources/db/migration/V1__bank.sql) defines columns, constraints, indexes, grants and the posting trigger. The [second migration](../src/main/resources/db/migration/V2__jpa_generated_identifiers.sql) lets the runtime role supply Hibernate-generated UUIDs on insert. Existing records retain their identifiers. Application data lives in `genreal`. HTTP integration tests use `genreal_test` and install a [test-only trigger](../src/test/resources/db/migration/R__failure_injection.sql) to simulate a failed credit.

```mermaid
erDiagram
    CUSTOMERS |o--o{ ACCOUNTS : owns
    CUSTOMERS ||--o{ REFRESH_TOKENS : authenticates
    CUSTOMERS ||--o{ TRANSACTIONS : initiates
    TRANSACTIONS ||--|{ LEDGER_ENTRIES : posts
    ACCOUNTS ||--o{ LEDGER_ENTRIES : records
    CUSTOMERS |o--o{ AUDIT_EVENTS : performs
```

Each customer account has exactly one owner. The internal clearing account has none and can go negative. Accounts start at zero. Money uses Java BigDecimal and PostgreSQL NUMERIC(19,2). The API validates scale before persistence. All accounts use INR.

Every transaction UUID doubles as its public reference. The unique pair of initiating customer and request key, plus request hash, protects the operation from duplicate posting. Failed operations leave no transaction. Each successful transaction has one negative entry for its source and one positive entry for its destination. The account statement uses creation time and transaction UUID for pagination. The original receipt uses the recorded balance after posting.

The runtime role has no grants to edit transaction or ledger history, delete customer records or directly change a balance. The separate migration role owns the schema. Refresh credentials are stored as hashes and grouped by session family.

## Reconciliation

Both checks should return zero rows. Investigate differences before changing any data.

```sql
SELECT a.id, a.balance, coalesce(sum(e.signed_amount), 0) AS ledger_total
FROM genreal.accounts a LEFT JOIN genreal.ledger_entries e ON e.account_id = a.id
GROUP BY a.id HAVING a.balance <> coalesce(sum(e.signed_amount), 0);

SELECT t.id FROM genreal.transactions t
LEFT JOIN genreal.ledger_entries e ON t.id = e.transaction_id
GROUP BY t.id HAVING count(e.account_id) <> 2 OR sum(e.signed_amount) <> 0;
```

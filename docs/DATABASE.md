# PostgreSQL storage

Flyway manages the schema. Application data lives in `genreal` and integration tests use `genreal_test`.

- [V1](../src/main/resources/db/migration/V1__bank.sql) created the original schema and posting trigger.
- [V2](../src/main/resources/db/migration/V2__jpa_generated_identifiers.sql) allowed Hibernate to assign UUIDs.
- [V3](../src/main/resources/db/migration/V3__java_posting.sql) removes the posting trigger and grants the writes needed by [PostingService](../src/main/java/com/bank/genreal/service/PostingService.java). Existing balances and entries carry forward.

Stop the earlier version before applying V3. The old application depends on the trigger and cannot safely post to a V3 database. Start the new application with Flyway enabled to apply the upgrade.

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

The runtime role can now update balances and insert ledger entries. It has read and insert access to financial history, with updates and deletes restricted. The service enforces the matching debit and credit. Direct database writes can bypass that pairing, so use the API for all postings. The separate migration role owns the schema. Refresh credentials are stored as hashes and grouped by session family.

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

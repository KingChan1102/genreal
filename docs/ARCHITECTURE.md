# Application structure

The API uses constructor injection and keeps transaction boundaries in the service layer. Hibernate validates the schema at startup. Flyway manages schema changes.

| Package | Responsibility |
| --- | --- |
| [controller](../src/main/java/com/bank/genreal/controller) | Bind HTTP requests and invoke a use case |
| [dto](../src/main/java/com/bank/genreal/dto) | Validate inputs and map response fields, excluding credential hashes and internal data |
| [service](../src/main/java/com/bank/genreal/service) | Coordinate authorization, locking, changes and auditing inside a transaction |
| [entity](../src/main/java/com/bank/genreal/entity) | Enforce ownership, status transitions, balance limits and transfer rules |
| [repository](../src/main/java/com/bank/genreal/repository) | Define Spring Data JPA queries and restrict each repository to required operations |
| [security](../src/main/java/com/bank/genreal/security) and [config](../src/main/java/com/bank/genreal/config) | Validate and issue JWTs, resolve current permissions, and limit login attempts |
| [exception](../src/main/java/com/bank/genreal/exception) | Translate application errors and database failures into HTTP responses |

## Trace a transfer in Java

Start in [PostingService.transfer](../src/main/java/com/bank/genreal/service/PostingService.java). Spring opens a transaction when the controller calls this public method through the service proxy. The class-level `@Transactional` also covers deposits and withdrawals. The private helper `post` runs inside the caller's transaction.

| Operation | Source (debit) | Destination (credit) | Receipt balance |
| --- | --- | --- | --- |
| Deposit | Clearing | Customer | Customer after credit |
| Withdrawal | Customer | Clearing | Customer after debit |
| Transfer | Sender | Recipient | Sender after debit |

1. Spring Security verifies the bearer JWT and the controller binds the request body and idempotency header.
2. The posting service validates a positive INR amount with at most two decimal places. It locks the caller's customer row, then checks the current status and role. This serializes retries with other writes by that customer.
3. A hash covers the operation, account, recipient and normalized amount. An existing key for this customer returns the original receipt if the hash matches or 409 otherwise.
4. The account repository locks both accounts in UUID order. [BankTransaction](../src/main/java/com/bank/genreal/entity/BankTransaction.java) checks ownership, account types, status and distinct endpoints. It assigns the source and destination.
5. `transactions.save` assigns the transaction UUID. [Account.debit and Account.credit](../src/main/java/com/bank/genreal/entity/Account.java) check the amounts and change balances on managed objects. Hibernate detects these changes and writes both updates when it flushes.
6. [LedgerEntry](../src/main/java/com/bank/genreal/entity/LedgerEntry.java) captures each signed amount and the balance immediately after the change. `ledger.saveAll` saves the pair. `audit.record` uses `MANDATORY` to join the same transaction.
7. The service builds the receipt from the customer's entry. Spring commits before returning the result to the controller. A runtime failure rolls back the balances, posting, retry key, entries and audit event together.

### Worked example

A sends B 40.00 INR. A starts with 100.00 and B starts with 10.00. The two entries are A (-40.00, balance 60.00) and B (+40.00, balance 50.00). Both have the same transaction ID and timestamp. If A later deposits 20.00, retrying the original transfer still returns 60.00 because `originalReceipt` reads the stored entry.

To explore rollback, open [the integration tests](../src/test/java/com/bank/genreal/GenrealApplicationTests.java) and find `failureAfterFlushRollsBackPostingAndAllowsRetry`. It sends the changes to PostgreSQL with `flush()`, then throws before commit. The same key can be used again because the failed attempt left no committed posting.

The clearing account serializes simulated cash movements. Transfers between independent customers can run concurrently. On transient lock contention the API returns 503. Clients can retry with backoff and the same key.

The authentication throttle uses process memory. Before running replicas, move that limit to a gateway or shared store.

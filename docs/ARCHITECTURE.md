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

## How a transfer works

1. Spring Security verifies the bearer JWT and the controller binds the request body and idempotency header.
2. The posting service validates a positive INR amount with at most two decimal places. It locks the caller's customer row, then checks the current status and role. This serializes retries with other writes by that customer.
3. A hash covers the operation, account, recipient and normalized amount. An existing key for this customer returns the original receipt if the hash matches or 409 otherwise.
4. The service looks up the recipient or the clearing account and locks both account rows in UUID order. The domain objects check ownership, account status, distinct endpoints, funds and balance limits.
5. Saving and flushing the transaction invokes the [PostgreSQL posting trigger](../src/main/resources/db/migration/V1__bank.sql). It validates the account types and initiator, updates both balances and creates two signed entries.
6. The service records an audit event and reads the resulting balance from the ledger entry. The account objects loaded before the trigger can still hold the opening balance in Hibernate's persistence context. The immutable entry also gives retries the original receipt. A failure rolls back the whole operation, including the key.

The clearing account serializes simulated cash movements. Transfers between independent customers can run concurrently. On transient lock contention the API returns 503. Clients can retry with backoff and the same key.

The authentication throttle uses process memory. Before running replicas, move that limit to a gateway or shared store.

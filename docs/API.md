# Local REST API

Base path: `/api/v1`. JSON request/response bodies. All endpoints except registration, login, and refresh require `Authorization: Bearer <access-token>`. Refresh requires a valid refresh credential. The default server URL is `http://127.0.0.1:8080`. See the [PowerShell demo](../scripts/demo.ps1) for a complete working client.

## Endpoints

| Method and path | Access and behavior |
| --- | --- |
| POST `/auth/register` | Public; create CUSTOMER; 201 |
| POST `/auth/login` | Public; authenticate and issue tokens; 200 |
| POST `/auth/refresh` | Refresh credential; rotate token and issue access token; 200 |
| POST `/auth/logout` | Authenticated; revoke supplied owned refresh-token family; 204 |
| GET `/customers/me` | Current profile; 200 |
| POST `/accounts` | CUSTOMER; create owned zero-balance account; 201 |
| GET `/accounts` | CUSTOMER; paginated owned accounts; 200 |
| GET `/accounts/{id}` | Owning CUSTOMER; details and balance; 200 |
| POST `/accounts/{id}/close` | Owning CUSTOMER; active and zero balance; 200 |
| POST `/accounts/{id}/deposits` | Owning CUSTOMER; simulated deposit; 201 |
| POST `/accounts/{id}/withdrawals` | Owning CUSTOMER; simulated withdrawal; 201 |
| POST `/transfers` | CUSTOMER owning source; transfer to active public account number; 201 |
| GET `/accounts/{id}/transactions` | Owning CUSTOMER; paginated history; 200 |
| GET `/transactions/{id}` | CUSTOMER owning either endpoint; 200; redact other party details |
| PATCH `/admin/accounts/{id}/status` | ADMIN; ACTIVE <-> FROZEN only; 200 |
| PATCH `/admin/customers/{id}/status` | ADMIN; ACTIVE/SUSPENDED; 200 |
| GET `/admin/audit-events` | ADMIN; paginated audit events; 200 |

An administrator account uses administrative routes, not customer money routes. Customer suspension revokes refresh families and blocks protected customer requests. Never allow an administrative status update to reopen CLOSED accounts.

## Request examples

Use at least 12 characters and at most 72 UTF-8 bytes for passwords. Register with the following fields.

```json
{"email":"customer@example.com","displayName":"Demo Customer","password":"<user-provided-password>"}
```

Login accepts the same email and password without displayName. It returns accessToken, refreshToken and expiresIn (600 seconds). For refresh or logout, send the refresh credential in this format.

```json
{"refreshToken":"<current-refresh-token>"}
```

Use the new refresh token after rotation. Logout also requires the bearer header. For administration send a JSON object with a single status field, for example `{"status":"FROZEN"}`.

Create an account with a type and currency. The resulting UUID is used in account paths. Share the accountNumber with senders.

```json
{"type":"SAVINGS","currency":"INR"}
```

For deposits and withdrawals send a fresh Idempotency-Key header per operation and a body like this.

```json
{"amount":"100.00","currency":"INR"}
```

Transfer with header `Idempotency-Key: <client-generated-UUID>`:

```json
{
  "sourceAccountId":"<owned-account-UUID>",
  "destinationAccountNumber":"<recipient-public-account-number>",
  "amount":"25.00",
  "currency":"INR"
}
```

Money uses decimal strings to preserve exact values across clients. Do not accept owner IDs, balances, timestamps, or roles from clients when creating accounts or registering users. Transfers return only the sender's resulting balance; destination balances and customer details are private.

Each successful money operation returns a receipt like this. The reference equals the transaction UUID.

```json
{
  "transactionId":"<transaction-UUID>",
  "reference":"<server-generated-reference>",
  "type":"TRANSFER",
  "status":"POSTED",
  "amount":"25.00",
  "currency":"INR",
  "accountBalanceAfter":"75.00",
  "createdAt":"2026-12-12T10:00:00Z"
}
```

Require idempotency keys of 1-128 printable ASCII characters for all three money endpoints. Scope keys to the customer across endpoints. Identical requests return the saved status/body; different canonical requests with the same key return 409. A stored balance in a replay is the balance after that operation, not a fresh balance query.

## History and errors

History accepts `from` (inclusive UTC), `to` (exclusive UTC), `type`, `cursor`, and `limit` (default 20, maximum 100). Return `{ "items": [], "nextCursor": null }` when empty. Account listing and audit listing use the same bounded pagination convention. Validate cursor and filter combinations.

Transaction detail is an array of entries visible to the caller. It contains both entries when the caller owns both accounts. Statement items include accountId, transactionId, reference, type, signedAmount, currency, balanceAfter and createdAt. The cursor is a timestamp and UUID pair. Treat it as opaque and keep filters unchanged across pages.

Application errors use this envelope. Authentication failures from the security filter may return a bare 401.

```json
{"code":"INSUFFICIENT_FUNDS","message":"insufficient funds","correlationId":"<request-id>"}
```

| Status | Meaning |
| --- | --- |
| 400 | Invalid input, currency/scale, missing key, or malformed cursor |
| 401 | Missing, invalid, or expired authentication |
| 403 | Role denied or caller suspended |
| 404 | Missing resource or resource not owned by caller |
| 409 | Insufficient funds, inactive account, nonzero closure, or key/request conflict |
| 422 | Recipient unavailable; do not distinguish missing, frozen, or closed recipient |
| 429 | Rate limit exceeded |
| 503 | Database unavailable or lock/retry budget exhausted; retry same key |

Unexpected failures return HTTP 500. After an uncertain response retry with the original key.

# Requirements

These requirements define the local simulation. See [implementation status](IMPLEMENTATION_PLAN.md) for remaining work.

## Users and roles

- CUSTOMER: register, sign in, manage their own accounts, send money, and view their own balances and history.
- ADMIN: manage customer/account status and review operational audit records. Administrative status does not grant permission to debit a customer's account or edit ledger records.

Registration always creates a CUSTOMER. Provision administrators separately. One person corresponds to one customer profile in the MVP; proving real-world identity and detecting duplicate people are outside scope.

## Core behavior

1. Register with a unique normalized email, display name, and password. Log in, refresh a session, and log out.
2. Open multiple savings or current accounts. Generate a unique public account number on the server; initialize the balance to zero.
3. List and retrieve only the authenticated customer's accounts.
4. Simulate deposits and withdrawals on an owned account. Clearly label these operations as demo functionality; arbitrary customer deposits must not exist in a real-money deployment.
5. Transfer funds from an owned account to another active customer account using its public account number, including between the sender's own accounts.
6. View paginated account history, filtered by time and transaction type, with money in/out, currency, reference, timestamp, and resulting balance.
7. Freeze/unfreeze accounts through an administrator. Owners may close an active account only when its balance is zero. Closed accounts cannot reopen and their history is retained.

## Money rules

- MVP currency: INR only. Reject other currencies and amounts with more than two fractional digits; never silently round a submitted amount.
- Amount must be positive and fit `NUMERIC(19,2)`. Reject operations that would overflow a balance.
- Customer balances cannot go below zero. There are no overdrafts, fees, interest, foreign exchange, joint accounts, or scheduled payments in the MVP.
- A transfer must use two different accounts and the same currency. Both must be active. Frozen or closed accounts reject incoming and outgoing money operations.
- Every successful operation writes a transaction, balanced ledger entries, and balance updates in one database commit.
- All money-changing requests require an idempotency key. Retrying the same request must never move money twice.
- Posted financial records cannot be updated or deleted. Correction workflows use new linked compensating transactions in a later milestone; there is no reversal endpoint in the MVP.
- Store timestamps in UTC and return ISO 8601 timestamps. Localize only in clients.

## Boundaries and defaults

No frontend is required initially; use API examples and integration tests. No external bank transfers, cards, loans, KYC workflow, notifications, Kafka processing, or Redis cache are required. Login rate limits and basic request limits are security controls; business daily transfer limits remain a future feature.

The hosted database provider and Kubernetes target can be chosen later without changing business logic. Use EKS for Kubernetes on AWS, or OpenShift; AWS itself is a cloud provider, not a Kubernetes distribution.

## Acceptance criteria

| Scenario | Expected result |
| --- | --- |
| A customer opens two accounts | Both belong to that customer and start at zero |
| Deposit 100.00, withdraw 25.00 | Balance is 75.00 with two posted operations |
| Transfer 20.00 to another account | Source loses 20.00 and destination gains 20.00 in one commit |
| Failure after source update | No balance or ledger change persists |
| Two concurrent withdrawals of 80.00 from 100.00 | Only one succeeds; final balance is 20.00 |
| Retry a successful request with its original key | Original response is returned; no additional entries |
| Reuse a key with a changed request | Conflict; no additional money movement |
| Read or debit another customer's account | Request denied without exposing its details |
| Transfer to frozen account or to the source itself | Request rejected with no financial change |
| Expired or incorrectly signed access token | Authentication fails |
| Close a nonzero account | Conflict; account remains open |
| Reconcile account entries | Their sum equals the stored balance |

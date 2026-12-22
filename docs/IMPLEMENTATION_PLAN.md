# Implementation status

## Local release

- [x] Java 25, Spring Boot, Gradle wrapper, Spring Data JPA, PostgreSQL and Flyway
- [x] Local provisioning, restricted runtime permissions and RSA key generation
- [x] Registration, JWT login, refresh rotation, replay detection and logout
- [x] Multiple accounts, ownership, status changes, closure and administration
- [x] Atomic deposits, withdrawals and transfers with duplicate protection
- [x] Transaction statements, cursor pagination and administrative audit records
- [x] [HTTP integration tests](../src/test/java/com/bank/genreal/GenrealApplicationTests.java) with concurrent withdrawals, opposite-direction transfers, refresh races and rollback after a JPA flush
- [x] [PowerShell demo](../scripts/demo.ps1)

## Follow-up work

- [ ] Broaden tests for claim validation and numeric boundaries.
- [ ] Add OpenAPI publication, request tracing, automated reconciliation alerts and CI.
- [ ] Move rate limits to a shared service and support signing key rotation.
- [ ] Add hosted PostgreSQL, backups, restore drills, container packaging and Kubernetes deployment per the [deployment plan](DEPLOYMENT.md).

The local project simulates cash movements. External payment networks, identity verification, fees, interest, reversals and multiple currencies remain outside the initial scope.

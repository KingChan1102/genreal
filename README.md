# Banking mini project

A local Spring Boot REST API for simulated INR accounts. Customers can open multiple savings and current accounts, deposit and withdraw demo funds, transfer to a public account number, and view statements. Administrators can freeze accounts, suspend customers and inspect audit events.

The application uses Java 25, the Gradle wrapper, Spring MVC, Spring Security, Spring Data JPA, Hibernate, Flyway and PostgreSQL. The server listens on loopback by default. This initial release has no browser interface or Kubernetes deployment.

## Start on this computer

**Upgrading from V2** — Stop older API processes before startup. Flyway applies [V3](src/main/resources/db/migration/V3__java_posting.sql) to move balance and ledger writes into the Java transaction. Use the new build for all subsequent postings. See [the transfer walkthrough](docs/ARCHITECTURE.md) for a worked example.

The local PostgreSQL database `banking` on port 5432 is configured. From the repository root in PowerShell, select the installed JDK for this terminal and start the API.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
.\gradlew.bat bootRun
```

Check [health](http://127.0.0.1:8080/actuator/health). If the API is already running, use the existing process. In a second terminal run the optional [demo](scripts/demo.ps1).

```powershell
.\scripts\demo.ps1
```

Each run creates a persistent demo customer with disposable credentials and two accounts. A 100.00 deposit, 25.00 withdrawal and 20.00 transfer leave balances of 55.00 and 20.00. The script checks those balances and prints the first account's statement. To create your own login, follow the [API guide](docs/API.md).

## Tests and packaging

```powershell
.\gradlew.bat clean build
& "$env:JAVA_HOME\bin\java.exe" -jar build\libs\genreal-0.0.1-SNAPSHOT.jar
```

Run the JAR from the repository root so it finds local settings. Stop the running JAR with Ctrl+C before a clean build so Windows can release the file lock. Gradle tests start an HTTP server on a random port and write synthetic data to the separate `genreal_test` schema. They require the configured PostgreSQL instance and leave test records for inspection.

## First setup on a new machine

Install JDK 25 and PostgreSQL, create the empty database `banking`, set `JAVA_HOME`, then run the following once with the appropriate path to psql.

```powershell
.\scripts\setup-local.ps1 -Psql 'C:\Program Files\PostgreSQL\16\bin\psql.exe'
```

The script prompts for the local postgres administrator credential when PGPASSWORD is unset. It creates the cluster roles `genreal_owner` and `genreal_app`, the schemas `genreal` and `genreal_test`, and a local RSA signing key. Keep the generated `.local/` directory private and out of source control. The application uses the owner only for Flyway migrations. Setup expects new role and schema names and does not reset existing credentials.

## Administration

Registration creates only customers. To provision an administrator, register a dedicated user with an email you control. Connect to banking as the schema owner or database administrator. Verify the identity first and substitute the correct lowercase email in this statement.

```sql
UPDATE genreal.customers SET role = 'ADMIN'
WHERE email = 'your-admin@example.test' AND role = 'CUSTOMER'
RETURNING id, email, role;
```

Check that exactly one intended row was returned. Sign in again. Admins cannot perform customer money operations.

## Documentation

- [Requirements and acceptance cases](docs/REQUIREMENTS.md)
- [API and request examples](docs/API.md)
- [Architecture](docs/ARCHITECTURE.md) and [database](docs/DATABASE.md)
- [Security](docs/SECURITY.md)
- [Hosted PostgreSQL and Kubernetes planning](docs/DEPLOYMENT.md)
- [Implementation status](docs/IMPLEMENTATION_PLAN.md)

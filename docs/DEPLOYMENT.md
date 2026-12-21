# Hosted PostgreSQL and Kubernetes plan

The [local setup](../README.md) uses a PostgreSQL database with separate application and migration users. Container orchestration and hosted database deployment are future work.

## Moving to hosted PostgreSQL

Provision the application schema and the genreal_app runtime role using provider-supported administrative access. Install the provider CA and use a hostname-verified JDBC connection such as `jdbc:postgresql://<host>:5432/<database>?sslmode=verify-full`. Prefer private networking or a restricted development IP allowlist.

Configure the following through environment variables or mounted secrets.

| Setting | Use |
| --- | --- |
| SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD | PostgreSQL connection for runtime |
| SPRING_FLYWAY_USER, SPRING_FLYWAY_PASSWORD | Schema owner during local migration |
| BANK_SCHEMA | Application schema, default genreal |
| BANK_KEYSTORE, BANK_KEYPASSWORD | Path and password for PKCS12 with alias bank |
| BANK_ISSUER, BANK_AUDIENCE | Environment-specific token validation |
| SERVER_ADDRESS | Bind address, currently loopback |

Move migrations to a separate job for hosted deployment. Disable Flyway in application replicas and remove owner credentials from their environment. Keep the local settings folder outside images. Run tests only against an isolated development database.

## Container and Kubernetes

1. Build and test using the Gradle wrapper and the declared JDK. Package a versioned image and push it to a private registry after scanning dependencies/image contents. Deploy an immutable tag or digest.
2. Add a Deployment, ClusterIP Service, ConfigMap, secret references, ServiceAccount, and HTTPS Ingress (or OpenShift Route). Run a migration Job before rolling out application code.
3. Run as non-root with a read-only root filesystem, dropped capabilities, `allowPrivilegeEscalation: false`, resource requests/limits, and a writable temporary volume where needed. Avoid fixed UID assumptions for OpenShift.
4. Configure startup, readiness, and liveness probes using intentionally exposed Actuator probe endpoints. Keep liveness independent of PostgreSQL so a database outage does not cause a restart loop. Include database connectivity in readiness if requests cannot function without it, accounting for the possibility all replicas become unready.
5. Configure graceful shutdown, request draining, bounded timeouts, and rolling updates. Start with one replica for development; use at least two plus a disruption budget for a high-availability exercise.
6. Restrict traffic with network policies: ingress to the API, application to PostgreSQL/DNS, and any explicitly required services. Avoid unnecessary Kubernetes API access from application pods.

Kubernetes security guidance recommends least privilege and explicit workload hardening; Secrets require appropriate RBAC and encryption-at-rest controls rather than relying on base64 encoding. See the [Kubernetes security checklist](https://kubernetes.io/docs/concepts/security/security-checklist/).

OpenShift commonly assigns arbitrary user IDs. Build an image whose required paths work under that model and the cluster's restricted security policy; do not grant broad `anyuid` permissions merely to make the application start. See [OpenShift image guidance](https://docs.redhat.com/en/documentation/openshift_container_platform/4.20/pdf/images/OpenShift_Container_Platform-4.20-Images-en-US.pdf).

## Target options

| Target | Proposed components |
| --- | --- |
| OpenShift | Deployment, Service, TLS Route, restricted workload policy, external PostgreSQL |
| AWS Kubernetes | EKS, image registry such as ECR, supported ingress controller, managed PostgreSQL such as RDS |

These are architecture options, not provisioned resources or a cost estimate. Verify current service versions, regional availability, and pricing before choosing a provider. Keep database and cluster in a nearby region/network to control latency. Restrict database access to application networking; inject secrets from the chosen secret manager.

## Operations and release gates

- Budget the total database connections across all replicas, migration jobs, and operators below the provider limit. Set connection-pool size and timeouts explicitly; autoscaling consumes more database connections.
- Monitor request latency/errors, failed logins, transaction failures, lock waits, connection-pool pressure, and ledger reconciliation failures. Avoid high-cardinality account/customer IDs in metric labels.
- Configure automated backups and point-in-time recovery where supported. Define recovery objectives before production use and test restoration into an isolated environment.
- Reconcile balances after restore. Restore idempotency records and ledger data consistently; stale or missing retry records can otherwise duplicate operations.
- Use backward-compatible expand/contract schema changes. Roll back an application image only when its schema remains compatible; do not assume destructive migrations can be reversed safely.
- Verify TLS, secret injection, migrations, probes, multi-replica concurrency, and restart behavior in staging before a deployment is considered complete.

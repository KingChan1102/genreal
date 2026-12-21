# Local security model

[Setup](../scripts/setup-local.ps1) creates a password-protected RSA signing key in the ignored `.local` folder. Keep its contents private. Production key custody and rotation remain future work.

Registration always creates a customer. Passwords require at least 12 characters and at most 72 UTF-8 bytes. The server uses BCrypt with cost 12. Authentication endpoints share a limit of 60 registration, login and refresh requests per source IP per minute in this single process.

Login issues a 10-minute RS256 access JWT and a random refresh credential. [Spring Security](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) verifies the signature, issuer, audience and time claims. Each protected action verifies current customer status and role in PostgreSQL. Account ownership is checked separately. Only the recipient's public account number is needed to send money.

Refresh tokens are stored as SHA-256 hashes and rotate with each use. A family expires after seven days. Replaying a consumed token revokes the family, so send only one refresh request at a time. Logout revokes the supplied family. An existing access token can still work until expiration. Suspension immediately blocks protected requests and revokes refresh sessions.

The API uses explicit bearer authorization and JSON refresh credentials. It does not authenticate via cookies. Keep this demo on loopback. Before exposing it remotely, configure TLS, secret management, shared request limits, an explicit browser policy if needed and controlled key rotation. Revisit CSRF protection if introducing cookie authentication.

Successful postings and account changes record the actor, event, resource and time. Authentication failures have limited audit coverage. Avoid logging tokens, passwords or financial request bodies. See the [administrator setup](../README.md#administration) for provisioning.

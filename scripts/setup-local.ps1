param([string]$Psql = 'psql', [string]$Database = 'banking')
# Provisions a fresh local database schema, restricted roles, and JWT signing key.
$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
if ($Database -notmatch '^[A-Za-z0-9_]+$') { throw 'Invalid database name' }
if (Test-Path .local/application.properties) { throw 'Local settings already exist.' }
[void](New-Item -ItemType Directory -Force .local)
function New-LocalSecret {
    # Generates an independent random password for each local credential.
    $bytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    [Convert]::ToBase64String($bytes)
}
$runtime = New-LocalSecret
$migrator = New-LocalSecret
$env:BANK_KEY_PASSWORD = New-LocalSecret
& "$env:JAVA_HOME/bin/keytool" -J-Xms16m -J-Xmx96m -genkeypair -alias bank -keyalg RSA -keysize 3072 -validity 3650 -dname CN=localhost -keystore .local/signing.p12 -storepass:env BANK_KEY_PASSWORD -storetype PKCS12
if ($LASTEXITCODE) { throw 'Unable to create signing key' }
if (!$env:PGPASSWORD) {
    $credential = Get-Credential -UserName postgres -Message 'Local PostgreSQL administrator'
    $env:PGPASSWORD = $credential.GetNetworkCredential().Password
}
try {
    @"
BEGIN;
CREATE ROLE genreal_owner LOGIN PASSWORD '$migrator';
CREATE ROLE genreal_app LOGIN PASSWORD '$runtime';
CREATE SCHEMA genreal AUTHORIZATION genreal_owner;
CREATE SCHEMA genreal_test AUTHORIZATION genreal_owner;
GRANT USAGE ON SCHEMA genreal,genreal_test TO genreal_app;
COMMIT;
"@ | & $Psql -X -w -q -v ON_ERROR_STOP=1 -h localhost -p 5432 -U postgres -d $Database
    if ($LASTEXITCODE) { throw 'Database provisioning failed. Check for existing roles or schemas.' }
    @"
spring.datasource.url=jdbc:postgresql://localhost:5432/$Database
spring.datasource.username=genreal_app
spring.datasource.password=$runtime
spring.flyway.user=genreal_owner
spring.flyway.password=$migrator
bank.key-password=$env:BANK_KEY_PASSWORD
"@ | Set-Content -Encoding ascii .local/application.properties
} finally {
    Remove-Item Env:PGPASSWORD,Env:BANK_KEY_PASSWORD -ErrorAction SilentlyContinue
}

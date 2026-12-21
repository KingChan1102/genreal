param([string]$Base = 'http://127.0.0.1:8080/api/v1')
# Runs a complete customer transaction flow against a running local API.
$ErrorActionPreference = 'Stop'
$email = "demo-$([guid]::NewGuid())@example.test"
$password = [guid]::NewGuid().ToString()
$headers = @{}

function Invoke-BankingDemo([string]$Path, $Payload, [switch]$Posting) {
    # Sends one API request and adds a fresh idempotency key for money movements.
    $params = @{Uri="$Base$Path"; Headers=$headers.Clone(); Method='Get'}
    if ($null -ne $Payload) {
        $params.Method = 'Post'
        $params.ContentType = 'application/json'
        $params.Body = $Payload | ConvertTo-Json -Compress
    }
    if ($Posting) { $params.Headers['Idempotency-Key'] = [guid]::NewGuid().ToString() }
    Invoke-RestMethod @params
}

$null = Invoke-BankingDemo '/auth/register' @{email=$email;password=$password;displayName='Demo customer'}
$session = Invoke-BankingDemo '/auth/login' @{email=$email;password=$password}
$headers.Authorization = "Bearer $($session.accessToken)"
$first = Invoke-BankingDemo '/accounts' @{type='SAVINGS';currency='INR'}
$second = Invoke-BankingDemo '/accounts' @{type='CURRENT';currency='INR'}
$null = Invoke-BankingDemo "/accounts/$($first.id)/deposits" @{amount='100.00';currency='INR'} -Posting
$null = Invoke-BankingDemo "/accounts/$($first.id)/withdrawals" @{amount='25.00';currency='INR'} -Posting
$null = Invoke-BankingDemo '/transfers' @{
    sourceAccountId=$first.id
    destinationAccountNumber=$second.accountNumber
    amount='20.00'
    currency='INR'
} -Posting
$accounts = (Invoke-BankingDemo '/accounts').items
$history = (Invoke-BankingDemo "/accounts/$($first.id)/transactions").items
if (($accounts | Where-Object id -eq $first.id).balance -ne '55.00' -or
    ($accounts | Where-Object id -eq $second.id).balance -ne '20.00' -or
    $history.Count -ne 3) { throw 'Unexpected balances or statement' }
$accounts | Format-Table type,currency,balance
$history | Format-Table type,signedAmount,balanceAfter
$null = Invoke-BankingDemo '/auth/logout' @{refreshToken=$session.refreshToken}

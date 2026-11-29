$ErrorActionPreference = 'Stop'

$envPath = Join-Path $PSScriptRoot '.env'
$examplePath = Join-Path $PSScriptRoot '.env.example'

if (-not (Test-Path -LiteralPath $envPath)) {
    Copy-Item -LiteralPath $examplePath -Destination $envPath
}

$dbUser = Read-Host 'MySQL application username (letters, digits, underscore)'
$dbPasswordSecure = Read-Host 'MySQL application password (16-128 letters, digits, dot, underscore or hyphen)' -AsSecureString
$rootPasswordSecure = Read-Host 'MySQL root password (16-128 letters, digits, dot, underscore or hyphen)' -AsSecureString
$adminEmail = Read-Host 'Administrator email'
$adminPasswordSecure = Read-Host 'Administrator password (16-128 letters, digits, dot, underscore or hyphen)' -AsSecureString
$adminPasswordConfirmSecure = Read-Host 'Confirm administrator password' -AsSecureString

function ConvertFrom-SecureInput([Security.SecureString]$Value) {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
    try {
        [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}

$dbPassword = ConvertFrom-SecureInput $dbPasswordSecure
$rootPassword = ConvertFrom-SecureInput $rootPasswordSecure
$adminPassword = ConvertFrom-SecureInput $adminPasswordSecure
$adminPasswordConfirm = ConvertFrom-SecureInput $adminPasswordConfirmSecure

$passwordPattern = '^[A-Za-z0-9._-]{16,128}$'
if ($dbUser -notmatch '^[A-Za-z0-9_]{1,32}$') {
    throw 'The MySQL username format is invalid.'
}
if ($adminEmail -notmatch '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$') {
    throw 'The administrator email format is invalid.'
}
foreach ($password in @($dbPassword, $rootPassword, $adminPassword)) {
    if ($password -notmatch $passwordPattern) {
        throw 'Passwords must be 16-128 characters using only letters, digits, dot, underscore or hyphen.'
    }
}
if ($adminPassword -cne $adminPasswordConfirm) {
    throw 'Administrator passwords do not match.'
}
if ($dbPassword -ceq $rootPassword -or $adminPassword -ceq $rootPassword) {
    throw 'Use distinct passwords for database and administrator accounts.'
}

$managedKeys = 'DB_USER', 'DB_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'ADMIN_EMAIL', 'ADMIN_PASSWORD'
$lines = Get-Content -LiteralPath $envPath |
    Where-Object { $line = $_; -not ($managedKeys | Where-Object { $line -match "^$($_)=" }) }
$lines += "DB_USER=$dbUser"
$lines += "DB_PASSWORD=$dbPassword"
$lines += "MYSQL_ROOT_PASSWORD=$rootPassword"
$lines += "ADMIN_EMAIL=$adminEmail"
$lines += "ADMIN_PASSWORD=$adminPassword"
[System.IO.File]::WriteAllLines($envPath, $lines, [System.Text.UTF8Encoding]::new($false))

Write-Output 'Local .env configured. Credential values were not displayed.'

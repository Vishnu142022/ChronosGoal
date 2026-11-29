[CmdletBinding()]
param(
    [string]$JavaHome = 'C:\Path\To\jdk-17',
    [string]$TomcatHome = 'C:\Path\To\tomcat-10.1',
    [string]$DatabaseUrl = 'jdbc:mysql://localhost:3306/discipline_os_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true'
)

$ErrorActionPreference = 'Stop'
$environmentNames = @(
    'JAVA_HOME', 'CATALINA_HOME', 'DB_URL', 'DB_USER',
    'DB_PASSWORD', 'ADMIN_EMAIL', 'ADMIN_PASSWORD'
)
$originalEnvironment = @{}
foreach ($name in $environmentNames) {
    $originalEnvironment[$name] = [Environment]::GetEnvironmentVariable(
        $name, 'Process')
}
$dbUser = Read-Host 'MySQL username'
$dbPasswordSecure = Read-Host 'MySQL password' -AsSecureString
$adminEmail = Read-Host 'Administrator email'
$adminPasswordSecure = Read-Host 'Administrator password' -AsSecureString

function ConvertTo-TemporaryPlainText {
    param([Security.SecureString]$Value)
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}

$dbPassword = ConvertTo-TemporaryPlainText $dbPasswordSecure
$adminPassword = ConvertTo-TemporaryPlainText $adminPasswordSecure
try {
    $env:JAVA_HOME = $JavaHome
    $env:CATALINA_HOME = $TomcatHome
    $env:DB_URL = $DatabaseUrl
    $env:DB_USER = $dbUser
    $env:DB_PASSWORD = $dbPassword
    $env:ADMIN_EMAIL = $adminEmail
    $env:ADMIN_PASSWORD = $adminPassword

    mvn -f backend\pom.xml clean package
    if ($LASTEXITCODE -ne 0) {
        throw 'Maven packaging failed.'
    }

    Copy-Item backend\target\discipline-os-backend.war `
        (Join-Path $TomcatHome 'webapps\discipline-os-backend.war') -Force
    & (Join-Path $TomcatHome 'bin\catalina.bat') run
}
finally {
    foreach ($name in $environmentNames) {
        [Environment]::SetEnvironmentVariable(
            $name, $originalEnvironment[$name], 'Process')
    }
    $dbPassword = $null
    $adminPassword = $null
    $dbPasswordSecure.Dispose()
    $adminPasswordSecure.Dispose()
}

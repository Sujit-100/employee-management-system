# Starts all services with the secrets from setup-local.ps1:
#
#   powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1 [-Build]
#   powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1 -Stop
#
# MySQL, RabbitMQ and Kafka must be running. The logs are in .ems\logs in your
# user folder. Every service gets only the secrets it needs.

param(
    [switch] $Stop,
    [switch] $Build,
    [string] $Folder = (Join-Path $env:USERPROFILE '.ems')
)

$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot
$logs = Join-Path $Folder 'logs'
$pidFile = Join-Path $Folder 'running.xml'

$db = 'DB_USERNAME', 'DB_PASSWORD'
$services = @(
    @{ Path = 'infrastructure\discovery-server'; Port = 8761; Secrets = @() }
    @{ Path = 'services\auth-service'; Port = 8085; Secrets = $db + 'JWT_PRIVATE_KEY', 'ADMIN_EMAIL', 'ADMIN_PASSWORD' }
    @{ Path = 'services\employee-service'; Port = 8081; Secrets = $db }
    @{ Path = 'services\payroll-service'; Port = 8082; Secrets = $db }
    @{ Path = 'services\attendance-service'; Port = 8083; Secrets = $db }
    @{ Path = 'services\notification-service'; Port = 8084; Secrets = $db }
    @{ Path = 'infrastructure\api-gateway'; Port = 8443; Secrets = 'TLS_CERTIFICATE', 'TLS_PRIVATE_KEY' }
)

function Test-Port([int] $Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try { $client.Connect('127.0.0.1', $Port); $true } catch { $false } finally { $client.Dispose() }
}

function Stop-Services {
    if (-not (Test-Path $pidFile)) { return }
    foreach ($entry in Import-Clixml $pidFile) {
        $process = Get-Process -Id $entry.Id -ErrorAction SilentlyContinue
        # Windows reuses numbers, so the start time must fit as well
        if ($process -and $process.StartTime -eq $entry.StartTime) {
            Stop-Process -Id $entry.Id -Force
            Write-Host "Stopped $($entry.Name)"
        }
    }
    Remove-Item $pidFile
}

if ($Stop) { Stop-Services; return }

$secretsFile = Join-Path $Folder 'secrets.xml'
if (-not (Test-Path $secretsFile)) { throw 'Run scripts\setup-local.ps1 first.' }
$secrets = Import-Clixml $secretsFile

foreach ($needed in @{ Name = 'RabbitMQ'; Port = 5672 }, @{ Name = 'Kafka'; Port = 9092 }) {
    if (-not (Test-Port $needed.Port)) { throw "$($needed.Name) is not running on port $($needed.Port)." }
}
foreach ($service in $services) {
    if (Test-Port $service.Port) { throw "Port $($service.Port) is already in use. Run with -Stop first?" }
}

New-Item -ItemType Directory -Force $logs | Out-Null
$running = @()

foreach ($service in $services) {
    $name = Split-Path $service.Path -Leaf
    $target = Join-Path $project "$($service.Path)\target"

    if ($Build -or -not (Get-Item "$target\*.jar" -ErrorAction SilentlyContinue)) {
        Write-Host "Building $name ..."
        Push-Location (Join-Path $project $service.Path)
        try {
            $wrapper = if (Test-Path .\mvnw.cmd) { '.\mvnw.cmd' } else { Join-Path $project 'mvnw.cmd' }
            & $wrapper -q -B package -DskipTests
            if ($LASTEXITCODE -ne 0) { throw "Building $name failed." }
        } finally { Pop-Location }
    }
    $jar = (Get-Item "$target\*.jar" | Select-Object -First 1).FullName
    $log = Join-Path $logs "$name.log"

    # Set only while this one service starts
    foreach ($key in $service.Secrets) {
        $value = $secrets[$key]
        if ($value -is [SecureString]) { $value = (New-Object System.Net.NetworkCredential('', $value)).Password }
        [Environment]::SetEnvironmentVariable($key, $value)
    }
    try {
        $process = Start-Process java -ArgumentList '-Xmx256m', '-jar', "`"$jar`"" -PassThru `
            -WindowStyle Hidden -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    } finally {
        foreach ($key in $service.Secrets) { [Environment]::SetEnvironmentVariable($key, $null) }
    }
    $running += [pscustomobject]@{ Name = $name; Id = $process.Id; StartTime = $process.StartTime }
    $running | Export-Clixml $pidFile

    # One after the other: the next ones need Eureka and the public key
    $end = (Get-Date).AddMinutes(4)
    while (-not (Test-Port $service.Port)) {
        if ($process.HasExited -or (Get-Date) -gt $end) {
            Stop-Services
            throw "$name did not start, see $log"
        }
        Start-Sleep -Milliseconds 500
    }
    Write-Host "Started $name (port $($service.Port))"
}

Write-Host "`nReady: https://localhost:8443 (the gateway may need half a minute to find all services)" -ForegroundColor Green

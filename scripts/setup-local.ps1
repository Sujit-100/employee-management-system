# Prepares this computer for the EMS. Run it yourself in a PowerShell window:
#
#   powershell -ExecutionPolicy Bypass -File scripts\setup-local.ps1
#
# It asks for the passwords, shows none of them and puts none of them in the
# project. Everything is kept in the folder .ems in your user folder:
#
#   secrets.xml     encrypted by Windows, only your user on this computer can read it
#   tls-*.pem       certificate and key for https://localhost
#   backup-*.sql    copy of the EMS databases, made before anything is changed
#
# Running it again is safe: the signing key, the certificate and the first
# admin are kept. Existing records are never changed.

param(
    [int] $MySqlPort = 3306,
    [string] $AppHost = 'localhost',
    [string] $Folder = (Join-Path $env:USERPROFILE '.ems'),
    # Asked for when missing
    [SecureString] $RootPassword,
    [SecureString] $NewRootPassword,
    [string] $AdminEmail,
    [SecureString] $AdminPassword
)

$ErrorActionPreference = 'Stop'
$AppUser = 'ems_app'
$Databases = 'employee_management_db', 'payroll_management_db',
    'attendance_management_db', 'notification_management_db', 'auth_management_db'

function Get-PlainText([SecureString] $Value) {
    (New-Object System.Net.NetworkCredential('', $Value)).Password
}

function Find-Program([string] $Name, [string[]] $Places) {
    $found = Get-Command $Name -ErrorAction SilentlyContinue
    if ($found) { return $found.Source }
    $file = Get-Item $Places -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($file) { return $file.FullName }
    throw "$Name was not found."
}

# The password goes through the environment of this window and the SQL through
# the input, because command lines are visible in the task manager
function Invoke-MySql([string] $User, [string] $Password, [string] $Sql) {
    $env:MYSQL_PWD = $Password
    try {
        $output = $Sql | & $mysql --protocol=tcp --host=127.0.0.1 --port=$MySqlPort `
            --user=$User --batch --skip-column-names --default-character-set=utf8mb4
        if ($LASTEXITCODE -ne 0) { throw 'MySQL did not accept this, see the message above.' }
        $output
    } finally {
        $env:MYSQL_PWD = $null
    }
}

function Read-NewPassword([string] $Prompt, [int] $Minimum, [bool] $MayBeEmpty) {
    while ($true) {
        $first = Read-Host $Prompt -AsSecureString
        $text = Get-PlainText $first
        if ($MayBeEmpty -and $text.Length -eq 0) { return $null }
        if ($text.Length -lt $Minimum -or $text.Length -gt 72 -or $text -notmatch '^[\x20-\x7E]+$') {
            Write-Host "  Use $Minimum to 72 letters, digits and symbols from the English keyboard."
        } elseif ($text -cne (Get-PlainText (Read-Host '  Again' -AsSecureString))) {
            Write-Host '  The two entries are different.'
        } else {
            return $first
        }
    }
}

function New-RandomPassword {
    $bytes = New-Object byte[] 24
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    $random.GetBytes($bytes)
    # The end satisfies servers that demand several kinds of characters
    (($bytes | ForEach-Object { $_.ToString('x2') }) -join '') + 'A-z9'
}

$mysql = Find-Program 'mysql.exe' 'C:\Program Files\MySQL\MySQL Server *\bin\mysql.exe'
$mysqldump = Find-Program 'mysqldump.exe' 'C:\Program Files\MySQL\MySQL Server *\bin\mysqldump.exe'
$openssl = Find-Program 'openssl.exe' 'C:\Program Files\Git\usr\bin\openssl.exe',
    'C:\Program Files\Git\*\bin\openssl.exe'
$OutputEncoding = New-Object System.Text.UTF8Encoding($false)

# ---------- Folder that only this user can open ----------
New-Item -ItemType Directory -Force $Folder | Out-Null
$me = [Security.Principal.WindowsIdentity]::GetCurrent().User.Value
icacls $Folder /inheritance:r /grant:r "*${me}:(OI)(CI)F" '*S-1-5-18:(OI)(CI)F' | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Could not protect $Folder." }

$secretsFile = Join-Path $Folder 'secrets.xml'
$secrets = @{}
if (Test-Path $secretsFile) { $secrets = Import-Clixml $secretsFile }

function Save-Secrets { $secrets | Export-Clixml $secretsFile }

# ---------- 1. MySQL login and backup ----------
Write-Host "`n1. MySQL" -ForegroundColor Cyan
if (-not $RootPassword) { $RootPassword = Read-Host 'Current password of the MySQL user root' -AsSecureString }
$root = Get-PlainText $RootPassword
$existing = @(Invoke-MySql root $root 'show databases;' | Where-Object { $_ -in $Databases })
Write-Host "  Login works. Existing EMS databases: $($existing.Count)"

if ($existing.Count -gt 0) {
    $backup = Join-Path $Folder ('backup-{0:yyyyMMdd-HHmmss}.sql' -f (Get-Date))
    $env:MYSQL_PWD = $root
    try {
        & $mysqldump --protocol=tcp --host=127.0.0.1 --port=$MySqlPort --user=root `
            --single-transaction --routines --result-file=$backup --databases $existing
        if ($LASTEXITCODE -ne 0) { throw 'The backup failed. Nothing was changed.' }
    } finally {
        $env:MYSQL_PWD = $null
    }
    Write-Host "  Backup: $backup"
}

# ---------- 2. Own MySQL user for the EMS ----------
Write-Host "`n2. MySQL user $AppUser with a new random password" -ForegroundColor Cyan
$appPassword = New-RandomPassword
$grants = ($Databases | ForEach-Object {
    "grant all privileges on ``$_``.* to '$AppUser'@'$AppHost';" }) -join "`n"
Invoke-MySql root $root @"
create user if not exists '$AppUser'@'$AppHost' identified by '$appPassword';
alter user '$AppUser'@'$AppHost' identified by '$appPassword';
$grants
"@
$secrets.DB_USERNAME = $AppUser
$secrets.DB_PASSWORD = ConvertTo-SecureString $appPassword -AsPlainText -Force
Save-Secrets
Invoke-MySql $AppUser $appPassword 'select 1;' | Out-Null
Write-Host '  Created and tested. It can only use the five EMS databases.'

# ---------- 3. Replace the exposed root password ----------
Write-Host "`n3. New password for root" -ForegroundColor Cyan
if (-not $NewRootPassword) {
    Write-Host '  The old one is in the Git history. Store the new one in a password manager:'
    Write-Host '  this script does not keep it. Press Enter to leave it unchanged.'
    $NewRootPassword = Read-NewPassword '  New password for root' 12 $true
}
if ($NewRootPassword) {
    $newRoot = Get-PlainText $NewRootPassword
    $escaped = $newRoot.Replace('\', '\\').Replace("'", "''")
    Invoke-MySql root $root "alter user user() identified by '$escaped';"
    Invoke-MySql root $newRoot 'select 1;' | Out-Null
    $root = $newRoot
    Write-Host '  Changed and tested.'
    $others = Invoke-MySql root $root "select concat(user, '@', host) from mysql.user where user = 'root' and concat(user, '@', host) <> current_user();"
    if ($others) { Write-Warning "These root accounts still have their old password: $($others -join ', ')" }
} else {
    Write-Warning 'root still has its old password.'
}

# ---------- 4. Key that signs the tokens ----------
Write-Host "`n4. Signing key for the tokens" -ForegroundColor Cyan
if ($secrets.JWT_PRIVATE_KEY) {
    Write-Host '  Kept.'
} else {
    $keyFile = Join-Path $Folder 'jwt.tmp'
    try {
        # openssl reports its progress as errors
        $ErrorActionPreference = 'Continue'
        & $openssl genpkey -quiet -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$keyFile.pem"
        & $openssl pkcs8 -topk8 -nocrypt -in "$keyFile.pem" -outform DER -out $keyFile
        $ErrorActionPreference = 'Stop'
        if ($LASTEXITCODE -ne 0) { throw 'openssl could not create the key.' }
        $secrets.JWT_PRIVATE_KEY = ConvertTo-SecureString `
            ([Convert]::ToBase64String([IO.File]::ReadAllBytes($keyFile))) -AsPlainText -Force
        Save-Secrets
    } finally {
        Remove-Item $keyFile, "$keyFile.pem" -ErrorAction SilentlyContinue
    }
    Write-Host '  Created.'
}

# ---------- 5. Certificate for https://localhost ----------
Write-Host "`n5. Certificate for https://localhost" -ForegroundColor Cyan
$certificate = Join-Path $Folder 'tls-cert.pem'
$certificateKey = Join-Path $Folder 'tls-key.pem'
$valid = $false
if ((Test-Path $certificate) -and (Test-Path $certificateKey)) {
    & $openssl x509 -in $certificate -noout -checkend 2592000 | Out-Null
    $valid = $LASTEXITCODE -eq 0
}
if ($valid) {
    Write-Host '  Kept.'
} else {
    # Not allowed to sign other certificates, so trusting it is harmless
    $settings = Join-Path $Folder 'tls.tmp'
    Set-Content $settings -Encoding ascii -Value @'
[req]
distinguished_name = name
x509_extensions = extensions
prompt = no
[name]
CN = localhost
[extensions]
subjectAltName = DNS:localhost, IP:127.0.0.1
basicConstraints = critical, CA:FALSE
keyUsage = critical, digitalSignature
extendedKeyUsage = serverAuth
'@
    $ErrorActionPreference = 'Continue'
    & $openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -noenc -days 365 -sha256 `
        -config $settings -keyout $certificateKey -out $certificate 2>$null
    $ErrorActionPreference = 'Stop'
    $failed = $LASTEXITCODE -ne 0
    Remove-Item $settings
    if ($failed) { throw 'openssl could not create the certificate.' }
    Write-Host "  Created: $certificate"
}
$secrets.TLS_CERTIFICATE = 'file:' + $certificate.Replace('\', '/')
$secrets.TLS_PRIVATE_KEY = 'file:' + $certificateKey.Replace('\', '/')

# ---------- 6. First admin of the EMS ----------
Write-Host "`n6. First admin of the EMS" -ForegroundColor Cyan
if ($secrets.ADMIN_EMAIL) {
    Write-Host '  Kept.'
} else {
    if (-not $AdminEmail) { $AdminEmail = Read-Host '  Email' }
    if (-not $AdminPassword) { $AdminPassword = Read-NewPassword '  Password (at least 12 characters)' 12 $false }
    $secrets.ADMIN_EMAIL = $AdminEmail
    $secrets.ADMIN_PASSWORD = $AdminPassword
    Write-Host '  Saved. The account is created when auth-service starts for the first time.'
}
Save-Secrets

Write-Host "`nDone. Start the EMS with scripts\start-local.ps1" -ForegroundColor Green

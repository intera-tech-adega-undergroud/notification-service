# Carrega as variaveis do arquivo .env (so para esta janela do PowerShell), garante Java 21 e inicia o servico.
# Uso: powershell -ExecutionPolicy Bypass -File .\run-local.ps1
#      powershell -ExecutionPolicy Bypass -File .\run-local.ps1 -JavaHome "C:\Users\lucas\.jdks\corretto-21.0.8"
param(
    [string]$JavaHome = ""
)

$ErrorActionPreference = "Stop"

function Get-JavaMajor([string]$jdkPath) {
    $exe = Join-Path $jdkPath "bin\java.exe"
    if (-not (Test-Path $exe)) { return 0 }
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $out = (& cmd /c "`"$exe`" -version 2>&1") -join " "
    $ErrorActionPreference = $prev
    if ($out -match 'version "(\d+)') { return [int]$Matches[1] }
    return 0
}

# --- Java 21 (o projeto foi compilado para 21) ---
$candidates = @()
if ($JavaHome) { $candidates += $JavaHome }
if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
$jdks = Join-Path $env:USERPROFILE ".jdks"
if (Test-Path $jdks) {
    $candidates += (Get-ChildItem $jdks -Directory | Sort-Object Name -Descending | ForEach-Object { $_.FullName })
}

$selected = $null
foreach ($c in $candidates) {
    if ((Get-JavaMajor $c) -ge 21) { $selected = $c; break }
}
if (-not $selected) {
    Write-Error "Java 21 nao encontrado. Informe o caminho: .\run-local.ps1 -JavaHome 'C:\Users\lucas\.jdks\corretto-21.0.8'"
}
$env:JAVA_HOME = $selected
$env:Path = (Join-Path $selected "bin") + ";" + $env:Path
Write-Host "Usando Java 21 em: $selected"

# --- .env ---
$envFile = Join-Path $PSScriptRoot ".env"
if (-not (Test-Path $envFile)) {
    Write-Error "Arquivo .env nao encontrado. Rode: Copy-Item .env.example .env  e preencha os valores."
}

Get-Content $envFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
        $name, $value = $line.Split("=", 2)
        Set-Item -Path "Env:$($name.Trim())" -Value $value.Trim()
    }
}

Write-Host "Variaveis carregadas. Provedor de e-mail: $env:NOTIFICATION_EMAIL_PROVIDER"

# Grava tambem o log em arquivo (usado por scripts\test-e2e.ps1). O console continua igual.
$logDir = Join-Path $PSScriptRoot "target\e2e"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$env:LOGGING_FILE_NAME = Join-Path $logDir "notification-service.log"
Set-Location $PSScriptRoot
& (Join-Path $PSScriptRoot "mvnw.cmd") spring-boot:run

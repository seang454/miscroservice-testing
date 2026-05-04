$ErrorActionPreference = 'Stop'

function Write-Step {
    param([string]$Message)
    Write-Host ""
    Write-Host "==> $Message"
}

function Escape-ForSingleQuotedString {
    param([string]$Value)
    return $Value.Replace("'", "''")
}

function Start-ServiceWindow {
    param(
        [string]$Name,
        [string]$ScriptPath
    )

    Write-Step "Starting $Name"
    Start-Process -FilePath powershell.exe -ArgumentList @(
        '-NoExit',
        '-ExecutionPolicy', 'Bypass',
        '-File', $ScriptPath
    )
}

function New-ServiceLauncherScript {
    param(
        [string]$Name,
        [string]$TaskPath,
        [string]$LogFile
    )

    $safeName = ($Name -replace '[^A-Za-z0-9_-]', '-')
    $scriptPath = Join-Path $launcherRoot "$safeName.ps1"

    $repoRootLiteral = Escape-ForSingleQuotedString $repoRoot
    $gradleHomeLiteral = Escape-ForSingleQuotedString $gradleUserHome
    $logFileLiteral = Escape-ForSingleQuotedString $LogFile
    $taskPathLiteral = Escape-ForSingleQuotedString $TaskPath
    $launcherLiteral = Escape-ForSingleQuotedString $gradleLauncher
    $nameLiteral = Escape-ForSingleQuotedString $Name

    $script = @'
$ErrorActionPreference = 'Stop'
Set-Location '__REPO_ROOT__'
$env:GRADLE_USER_HOME = '__GRADLE_HOME__'

Write-Host ''
Write-Host '[__NAME__] Writing log to: __LOG_FILE__'

try {
    & '__LAUNCHER__' -p '__REPO_ROOT__' --no-daemon '__TASK_PATH__' 2>&1 | Tee-Object -FilePath '__LOG_FILE__' -Append
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle exited with code $LASTEXITCODE"
    }
    Write-Host ''
    Write-Host '[__NAME__] finished successfully.'
}
catch {
    Write-Host ''
    Write-Host '[__NAME__] FAILED'
    Write-Host $_.Exception.Message
    throw
}
finally {
    Write-Host ''
    Write-Host '[__NAME__] Window will stay open so you can read the output.'
    Read-Host 'Press Enter to close this window'
}
'@

    $script = $script.Replace('__REPO_ROOT__', $repoRootLiteral)
    $script = $script.Replace('__GRADLE_HOME__', $gradleHomeLiteral)
    $script = $script.Replace('__LOG_FILE__', $logFileLiteral)
    $script = $script.Replace('__LAUNCHER__', $launcherLiteral)
    $script = $script.Replace('__TASK_PATH__', $taskPathLiteral)
    $script = $script.Replace('__NAME__', $nameLiteral)

    Set-Content -Path $scriptPath -Value $script -Encoding utf8
    return $scriptPath
}

function Start-RootGradleTask {
    param(
        [string]$Name,
        [string]$TaskPath
    )

    $safeName = ($Name -replace '[^A-Za-z0-9_-]', '-')
    $logFile = Join-Path $logRoot "$safeName.log"
    $scriptPath = New-ServiceLauncherScript -Name $Name -TaskPath $TaskPath -LogFile $logFile
    Start-ServiceWindow -Name $Name -ScriptPath $scriptPath
}

function Assert-CommandExists {
    param([string]$Name)
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required command '$Name' was not found on PATH."
    }
}

function Start-DockerCompose {
    param(
        [string]$Name,
        [string]$ComposeFile
    )

    Assert-CommandExists 'docker'
    Write-Step "Starting $Name"
    docker compose -f $ComposeFile up -d
}

function Wait-ForPort {
    param(
        [int]$Port,
        [int]$TimeoutSeconds = 120
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $result = Test-NetConnection localhost -Port $Port -WarningAction SilentlyContinue
        if ($result.TcpTestSucceeded) {
            return
        }
        Start-Sleep -Seconds 2
    }

    throw "Timed out waiting for localhost:$Port"
}

Write-Host "ITP Banking startup"
Write-Host "This script starts infrastructure first, then opens each service in a separate process."

Assert-CommandExists 'docker'

$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$logRoot = Join-Path $repoRoot 'logs'
$launcherRoot = Join-Path $logRoot 'launchers'
$gradleUserHome = Join-Path $repoRoot '.gradle-home'
$gradleLauncher = Join-Path $repoRoot 'microservices\customer-service\gradlew.bat'

New-Item -ItemType Directory -Force -Path $logRoot | Out-Null
New-Item -ItemType Directory -Force -Path $launcherRoot | Out-Null
New-Item -ItemType Directory -Force -Path $gradleUserHome | Out-Null

if (-not (Test-Path (Join-Path $repoRoot 'deployment\itp-postgres\docker-compose.yml'))) {
    throw "Run this script from the repo root."
}

if (-not (Get-Command 'gradle' -ErrorAction SilentlyContinue)) {
    Write-Host "Warning: system 'gradle' was not found. This script will use the bundled wrapper from microservices\customer-service."
}

Write-Step "Creating Docker networks if needed"
docker network inspect itp-net *> $null 2>&1
if ($LASTEXITCODE -ne 0) { docker network create itp-net | Out-Null }
docker network inspect vault-net *> $null 2>&1
if ($LASTEXITCODE -ne 0) { docker network create vault-net | Out-Null }

Start-DockerCompose -Name 'PostgreSQL' -ComposeFile (Join-Path $repoRoot 'deployment\itp-postgres\docker-compose.yml')
Start-DockerCompose -Name 'Redis' -ComposeFile (Join-Path $repoRoot 'deployment\redis\docker-compose.yml')
Start-DockerCompose -Name 'Kafka, Schema Registry, and Debezium' -ComposeFile (Join-Path $repoRoot 'deployment\event-driven-infra\docker-compose.yml')
Start-DockerCompose -Name 'Vault' -ComposeFile (Join-Path $repoRoot 'deployment\vault-server\docker-compose.yml')

Write-Host ""
Write-Host "Config Server note:"
Write-Host "  spring-cloud\configserver now uses native mode and reads from the local config-repo folder."
Write-Host "  Service logs will be written to $logRoot."

Start-RootGradleTask -Name 'Eureka Server' -TaskPath ':spring-cloud:eurekaserver:bootRun'
Wait-ForPort -Port 8761 -TimeoutSeconds 180

Start-RootGradleTask -Name 'Config Server' -TaskPath ':spring-cloud:configserver:bootRun'
Wait-ForPort -Port 8888 -TimeoutSeconds 180

Start-RootGradleTask -Name 'IAM Service' -TaskPath ':spring-cloud:iam-service:bootRun'
Wait-ForPort -Port 9090 -TimeoutSeconds 180

Start-RootGradleTask -Name 'Customer Service' -TaskPath ':microservices:customer-service:bootRun'
Start-RootGradleTask -Name 'Account Service' -TaskPath ':microservices:account-service:bootRun'
Start-RootGradleTask -Name 'Account Query Service' -TaskPath ':microservices:account-query-service:bootRun'
Start-RootGradleTask -Name 'Pipeline Service' -TaskPath ':microservices:pipeline-service:bootRun'
Start-RootGradleTask -Name 'Gateway Server' -TaskPath ':spring-cloud:gateway-server:bootRun'
Start-RootGradleTask -Name 'Front BFF' -TaskPath ':spring-cloud:front-bff:bootRun'
Start-RootGradleTask -Name 'Admin BFF' -TaskPath ':spring-cloud:admin-bff:bootRun'

Write-Host ""
Write-Host "Startup commands launched."
Write-Host "If a window closes unexpectedly, check the matching log file in $logRoot."

[CmdletBinding()]
param(
    [string]$MavenExecutable,
    [string]$MavenSettings,
    [string]$ClasspathFile,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

# Keep the local development signing key across restarts. Never write it to Git or logs.
if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
    $localDirectory = Join-Path $projectRoot '.local'
    $secretPath = Join-Path $localDirectory 'jwt-secret.txt'
    if (!(Test-Path -LiteralPath $secretPath)) {
        New-Item -ItemType Directory -Path $localDirectory -Force | Out-Null
        $randomBytes = New-Object byte[] 64
        $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($randomBytes) } finally { $generator.Dispose() }
        [System.IO.File]::WriteAllText($secretPath, [Convert]::ToBase64String($randomBytes))
    }
    $env:JWT_SECRET = [System.IO.File]::ReadAllText($secretPath).Trim()
    # Spring/IntelliJ also read this ignored local file when no environment variable is set.
    [System.IO.File]::WriteAllText((Join-Path $localDirectory 'application.properties'), 'JWT_SECRET=' + $env:JWT_SECRET + [Environment]::NewLine)
}

# Optional cached launch for a project that has already been compiled.
if ($ClasspathFile) {
    if (![System.IO.Path]::IsPathRooted($ClasspathFile)) { $ClasspathFile = Join-Path $projectRoot $ClasspathFile }
    $runtimeClasspath = (Join-Path $projectRoot 'target/classes') + [System.IO.Path]::PathSeparator + [System.IO.File]::ReadAllText($ClasspathFile).Trim()
    Push-Location $projectRoot
    try {
        & java '-Dspring.devtools.restart.enabled=false' -cp $runtimeClasspath com.hungthinh.hungthinh.HungthinhApplication '--server.address=127.0.0.1' '--spring.jpa.show-sql=false'
        if ($LASTEXITCODE -ne 0) { throw "Backend exited with code $LASTEXITCODE." }
    } finally { Pop-Location }
    return
}

if ([string]::IsNullOrWhiteSpace($MavenExecutable)) {
    $mavenCommand = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mavenCommand) { $MavenExecutable = $mavenCommand.Source }
    else { $MavenExecutable = Join-Path $projectRoot 'mvnw.cmd' }
}
$mavenArguments = @()
if ($MavenSettings) { $mavenArguments += @('-s', $MavenSettings) }
if ($Offline) { $mavenArguments += '-o' }
$mavenArguments += @('-DskipTests', 'spring-boot:run', '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.jpa.show-sql=false')

Write-Host 'Starting Spring Boot at http://127.0.0.1:8080 using the configured PostgreSQL and Redis.'
Write-Host 'Keep this terminal running. Frontend is served separately at http://127.0.0.1:8081.'
Push-Location $projectRoot
try {
    & $MavenExecutable @mavenArguments
    if ($LASTEXITCODE -ne 0) { throw "Backend startup failed (exit code $LASTEXITCODE). See the Maven/Spring error above." }
} finally { Pop-Location }

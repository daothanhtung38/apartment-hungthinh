param([string]$Maven = '', [string]$Settings = '')
$ErrorActionPreference = 'Stop'
foreach ($taskName in @('TEST_JDBC_URL','TEST_JDBC_USERNAME','TEST_JDBC_PASSWORD')) {
    if (-not [Environment]::GetEnvironmentVariable($taskName)) { throw "Set $taskName for a dedicated test database." }
}
$taskRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
foreach ($taskModule in @('CV','SEPAY','DEVICE','FEEDBACK','NOTIFICATION','RESIDENT')) {
    Set-Item -Path "Env:$($taskModule)_TEST_JDBC_URL" -Value $env:TEST_JDBC_URL
    Set-Item -Path "Env:$($taskModule)_TEST_JDBC_USERNAME" -Value $env:TEST_JDBC_USERNAME
    Set-Item -Path "Env:$($taskModule)_TEST_JDBC_PASSWORD" -Value $env:TEST_JDBC_PASSWORD
    if ($taskModule -eq 'CV') { $env:RUN_CV_INTEGRATION_TESTS = 'true' }
    else { Set-Item -Path "Env:RUN_$($taskModule)_POSTGRES_TESTS" -Value 'true' }
}
$env:RUN_REDIS_INTEGRATION_TESTS = 'true'
$env:JAVA_TOOL_OPTIONS = ($env:JAVA_TOOL_OPTIONS + ' -Duser.timezone=Asia/Ho_Chi_Minh').Trim()
if (-not $Maven) { $Maven = Join-Path $taskRoot 'mvnw.cmd' }
$taskArguments = @('test')
if ($Settings) { $taskArguments += @('-s', $Settings) }
Push-Location $taskRoot
try { & $Maven @taskArguments; $taskExit = $LASTEXITCODE } finally { Pop-Location }
exit $taskExit

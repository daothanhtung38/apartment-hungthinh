param([int]$Port = 18081)
$ErrorActionPreference = 'Stop'
$taskRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$taskDirectory = Join-Path $taskRoot '.local'
$taskOutput = Join-Path $taskDirectory 'demo.env'
if (Test-Path -LiteralPath $taskOutput) { throw 'The .local/demo.env file already exists. Reuse it or rename it before generating another environment.' }
if ($Port -lt 1024 -or $Port -gt 65535) { throw 'Use a port between 1024 and 65535.' }
New-Item -ItemType Directory -Path $taskDirectory -Force | Out-Null
$taskPassword = 'Demo-' + [guid]::NewGuid().ToString('N')
$taskJwt = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
[IO.File]::WriteAllLines($taskOutput, @(
    ('DB_PASSWORD=' + [guid]::NewGuid().ToString('N')),
    ('JWT_SECRET=' + $taskJwt),
    'BOOTSTRAP_ADMIN_USERNAME=demo_admin',
    ('BOOTSTRAP_ADMIN_PASSWORD=' + $taskPassword),
    ('DEMO_PASSWORD=' + $taskPassword),
    'STORAGE_ACCESS_KEY=demo-storage',
    ('STORAGE_SECRET_KEY=' + [guid]::NewGuid().ToString('N')),
    ('HTTP_PORT=' + $Port),
    'SEPAY_ENABLED=false'
))
Write-Output "Created $taskOutput. Credentials are stored in that ignored file."

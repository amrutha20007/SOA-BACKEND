# Builds and starts BIBLIOTECH in Docker, then checks it. Output is also saved in deploy\docker-run.log
$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
Set-Location $project
$log = Join-Path $PSScriptRoot 'docker-run.log'
"Run started $(Get-Date)" | Out-File $log -Encoding utf8
function Say($t) { Write-Host $t; $t | Out-File $log -Append -Encoding utf8 }
function Run($block) { & $block 2>&1 | ForEach-Object { Say "$_" } }

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Say 'RESULT: docker command not found'; exit 1 }
docker info 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    Say 'Starting Docker Desktop...'
    Start-Process "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe" -ErrorAction SilentlyContinue
    for ($i = 0; $i -lt 48; $i++) { Start-Sleep 5; docker info 2>&1 | Out-Null; if ($LASTEXITCODE -eq 0) { break } }
    if ($LASTEXITCODE -ne 0) { Say 'RESULT: Docker engine did not start'; Run { docker info }; exit 1 }
}
Say 'Building and starting containers (the first time takes 5 to 15 minutes)...'
Run { docker compose --env-file secrets.properties up -d --build }
if ($LASTEXITCODE -ne 0) { Say 'RESULT: compose failed'; Run { docker compose --env-file secrets.properties ps -a }; exit 1 }

Start-Sleep 45
Run { docker compose --env-file secrets.properties ps }
Say '--- Checks through the Docker gateway ---'
try {
    $login = Invoke-RestMethod -Method Post -Uri http://localhost:9080/api/auth/login -ContentType 'application/json' -Body '{"username":"student","password":"student123"}'
    Say "Login OK: $($login.username) $($login.role)"
    $books = Invoke-RestMethod http://localhost:9080/api/books
    Say "Books through gateway: $(@($books).Count)"
    $mine = Invoke-RestMethod http://localhost:9080/api/reservations/my -Headers @{ Authorization = "Bearer $($login.token)" }
    Say 'Reservation API OK'
    $apps = Invoke-RestMethod http://localhost:9761/eureka/apps -Headers @{ Accept = 'application/json' }
    foreach ($a in $apps.applications.application) { Say "Eureka: $($a.name) instances=$(@($a.instance).Count)" }
    Run { docker volume ls --filter name=bibliotech }
    Say 'RESULT: Docker deployment is working'
} catch { Say "RESULT: check failed - $($_.Exception.Message)"; Run { docker compose --env-file secrets.properties logs --tail 25 } }
Start-Process http://localhost:9000

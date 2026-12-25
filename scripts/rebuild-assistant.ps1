# Reconstruit uniquement l'assistant IA sans modifier les volumes ni les credits.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    Write-Host '=== Reconstruction de ebankbot ==='
    & docker compose --profile legacy-ai build --no-cache ebankbot
    if ($LASTEXITCODE -ne 0) { throw "La compilation a echoue (code $LASTEXITCODE)." }

    Write-Host '=== Recreation du conteneur ==='
    & docker compose --profile legacy-ai up -d --force-recreate --no-deps ebankbot
    if ($LASTEXITCODE -ne 0) { throw "Le demarrage a echoue (code $LASTEXITCODE)." }

    Write-Host '=== Attente du demarrage Spring Boot (maximum 4 minutes) ==='
    $started = $false
    $deadline = (Get-Date).AddMinutes(4)
    while ((Get-Date) -lt $deadline) {
        $logs = & docker compose --profile legacy-ai logs --tail=120 ebankbot 2>&1
        if (($logs -join "`n") -match 'Started EbankbotApplication') { $started = $true; break }
        Start-Sleep -Seconds 5
    }
    & docker compose --profile legacy-ai ps -a ebankbot
    if ($started) {
        Write-Host 'Spring Boot a demarre. Lancement du test de diagnostic.'
        & (Join-Path $PSScriptRoot 'test-assistant.ps1')
    } else {
        Write-Host 'Demarrage non confirme. Diagnostic des services :'
        & (Join-Path $PSScriptRoot 'test-assistant.ps1')
    }
} finally { Pop-Location }

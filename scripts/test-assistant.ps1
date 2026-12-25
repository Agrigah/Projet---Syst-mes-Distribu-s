# Diagnostic local de l'assistant IA (donnees fictives). Aucune demande de credit n'est modifiee.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    $settings = @{}
    foreach ($line in [IO.File]::ReadAllLines((Join-Path $root '.env'))) {
        if ($line -match '^([A-Z_]+)=(.*)$') { $settings[$Matches[1]] = $Matches[2].Trim().Trim('"').Trim("'") }
    }
    $key = $settings['GEMINI_API_KEY']
    $model = $settings['GEMINI_MODEL']
    if (!$model) { $model = 'gemini-3.5-flash-lite' }

    function SafeText([string]$value) {
        foreach ($name in 'GEMINI_API_KEY','TELEGRAM_BOT_TOKEN','BOT_CLIENT_SECRET','POSTGRES_PASSWORD','KEYCLOAK_ADMIN_PASSWORD') {
            $secret = $settings[$name]
            if ($secret) { $value = $value.Replace($secret, '[SECRET MASQUE]') }
        }
        return $value
    }
    function ExplainFailure($failure) {
        if ($failure.Exception.Response) {
            Write-Host ('HTTP ' + [int]$failure.Exception.Response.StatusCode)
        } else { Write-Host (SafeText $failure.Exception.Message) }
        if ($failure.ErrorDetails.Message) { Write-Host (SafeText $failure.ErrorDetails.Message) }
    }

    Write-Host "=== 1. Disponibilite de Gemini ($model) ==="
    if (!$key) { Write-Host 'GEMINI_API_KEY absente dans .env' } else {
        try {
            $meta = Invoke-RestMethod -Uri "https://generativelanguage.googleapis.com/v1beta/models/$model" -Headers @{ 'x-goog-api-key' = $key } -TimeoutSec 25
            Write-Host ('OK : ' + $meta.name)
        } catch { ExplainFailure $_ }
    }

    Write-Host '=== 2. Etat du conteneur ==='
    & docker compose --profile legacy-ai ps -a ebankbot

    Write-Host '=== 3. Appel de la Gateway en tant que conseiller ==='
    try {
        $token = (Invoke-RestMethod -Uri 'http://localhost:8080/realms/ebank/protocol/openid-connect/token' -Method Post -ContentType 'application/x-www-form-urlencoded' -Body @{ client_id='ebank-demo-cli'; grant_type='password'; username='conseiller'; password='Demo123!' } -TimeoutSec 20).access_token
        if (!$token) { throw 'Aucun jeton conseiller recu' }
        Write-Host 'Keycloak OK'
        $query = [uri]::EscapeDataString('Liste tous les clients de la banque.')
        $conversation = [guid]::NewGuid().ToString()
        $result = Invoke-WebRequest -UseBasicParsing -Uri "http://localhost:9999/EBANKBOT/chat?query=$query&conversationId=$conversation" -Headers @{ Authorization = "Bearer $token" } -TimeoutSec 150
        Write-Host ("HTTP {0} - longueur de la reponse : {1}" -f $result.StatusCode, $result.Content.Length)
    } catch { ExplainFailure $_ }

    Write-Host '=== 4. Dernieres erreurs des services ==='
    $lines = & docker compose --profile legacy-ai logs --since=5m --tail=180 ebankbot gatewayservice 2>&1
    $lines | ForEach-Object { SafeText ([string]$_) } | Where-Object { $_ -match 'ERROR|WARN|Exception|Caused by:|Started EbankbotApplication|No servers|503|429|Unauthorized' } | Select-Object -Last 60 | ForEach-Object { Write-Host $_ }
} finally { Pop-Location }

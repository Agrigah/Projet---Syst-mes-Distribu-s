# Tests d'integration locaux : une seule demande fictive supplementaire est creee.
# Les deux demandes existantes du client ne sont ni modifiees ni supprimees.
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
$base='http://127.0.0.1:9999/api/credits'
$noticeUrl='http://127.0.0.1:9999/api/notifications'
$oidc='http://127.0.0.1:8080/realms/ebank'

function Get-Token([string]$user){
  for($attempt=1;$attempt -le 6;$attempt++){
    try{
      $response=Invoke-RestMethod -Method Post -Uri "$oidc/protocol/openid-connect/token" -ContentType 'application/x-www-form-urlencoded' -Body @{client_id='ebank-demo-cli';grant_type='password';username=$user;password='Demo123!'} -TimeoutSec 20
      if(!$response.access_token){throw 'Reponse Keycloak sans access_token.'}
      return $response.access_token
    }catch{
      if($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -lt 500){throw "Keycloak a refuse le compte de demonstration $user (HTTP $([int]$_.Exception.Response.StatusCode)). Verifiez le realm ebank et ebank-demo-cli."}
      if($attempt -eq 6){throw "Keycloak inaccessible sur le port 8080. Executez : docker compose logs --tail=100 keycloak. Derniere erreur : $($_.Exception.Message)"}
      Start-Sleep -Seconds 5
    }
  }
}
function Assert-Test([bool]$condition,[string]$label){
  if(!$condition){throw "ECHEC : $label"}; Write-Host "OK : $label" -ForegroundColor Green
}
function Check-Status([int]$expected,[string]$method,[string]$url,[hashtable]$headers,$body=$null){
  $params=@{Method=$method;Uri=$url;Headers=$headers;TimeoutSec=20;ErrorAction='Stop'}
  if($null -ne $body){$params.ContentType='application/json';$params.Body=($body|ConvertTo-Json -Compress)}
  $actual=200
  try{$response=Invoke-WebRequest -UseBasicParsing @params; $actual=[int]$response.StatusCode}catch{if($_.Exception.Response){$actual=[int]$_.Exception.Response.StatusCode}else{throw}}
  Assert-Test ($actual -eq $expected) "$method $url HTTP $actual (attendu $expected)"
}
function Wait-Until([scriptblock]$predicate,[int]$timeoutSeconds,[string]$label){
  $limit=(Get-Date).AddSeconds($timeoutSeconds)
  do{if(& $predicate){Write-Host "OK : $label" -ForegroundColor Green;return};Start-Sleep -Seconds 3}while((Get-Date) -lt $limit)
  throw "Delai depasse : $label"
}
try{
  Write-Host '=== 1. INFRASTRUCTURE ==='
  & docker compose up -d --wait --wait-timeout 420 kafka credit-db notification-db
  if($LASTEXITCODE -ne 0){throw 'Kafka ou les bases ne sont pas prets.'}
  & docker compose up -d keycloak creditservice notificationservice gatewayservice
  if($LASTEXITCODE -ne 0){throw 'Impossible de demarrer Keycloak, Credit Service, Notification Service ou Gateway.'}
  Wait-Until {try{$discovery=Invoke-RestMethod -Uri "$oidc/.well-known/openid-configuration" -TimeoutSec 5;return ($discovery.issuer -eq 'http://localhost:8080/realms/ebank' -and [bool]$discovery.token_endpoint)}catch{return $false}} 240 'realm ebank pret (Keycloak)'

  Write-Host '=== 2. IDENTITES ET SECURITE ==='
  $hc=@{Authorization='Bearer '+(Get-Token 'client1')}
  $h2=@{Authorization='Bearer '+(Get-Token 'client2')}
  $ha=@{Authorization='Bearer '+(Get-Token 'conseiller')}
  Wait-Until {try{Invoke-RestMethod -Uri $base -Headers $hc -TimeoutSec 5 | Out-Null;return $true}catch{return $false}} 180 'Gateway et API de credit pretes avec le JWT client'
  $existing=Invoke-RestMethod -Uri $base -Headers $hc -TimeoutSec 20
  $telegram=@($existing|Where-Object {$_.channel -eq 'TELEGRAM'}|Select-Object -First 1)
  $angular=@($existing|Where-Object {$_.channel -eq 'ANGULAR'}|Select-Object -First 1)
  Assert-Test ($telegram.Count -eq 1 -and $angular.Count -eq 1) 'client1 retrouve les deux canaux dans son espace'
  Check-Status 401 GET $base @{}
  Check-Status 200 GET "$base/$($telegram[0].reference)" $hc
  Check-Status 404 GET "$base/$($telegram[0].reference)" $h2
  Check-Status 403 GET "$base/advisor/dashboard" $hc
  Check-Status 403 POST "$base/advisor/$($telegram[0].reference)/decision" $hc @{status='ACCEPTED';reason='Test autorisation uniquement'}
  Check-Status 403 POST $base $ha @{amount=1000;duration=5;requestId=[guid]::NewGuid().ToString()}

  Write-Host '=== 3. TABLEAU DE BORD ET FILTRE ==='
  $day=([DateTimeOffset]::Parse([string]$telegram[0].submittedAt)).UtcDateTime.ToString('yyyy-MM-dd')
  $qs="?from=$day&to=$day"
  $filtered=Invoke-RestMethod -Uri "$base/advisor/requests$qs" -Headers $ha -TimeoutSec 20
  $stats=Invoke-RestMethod -Uri "$base/advisor/dashboard$qs" -Headers $ha -TimeoutSec 20
  Assert-Test (@($filtered|Where-Object {$_.status -eq 'PENDING'}).Count -eq $stats.pending) 'compteur en attente selon la periode'
  Assert-Test (@($filtered|Where-Object {$_.status -eq 'ACCEPTED'}).Count -eq $stats.accepted) 'compteur acceptees selon la periode'
  Assert-Test (@($filtered|Where-Object {$_.status -eq 'REFUSED'}).Count -eq $stats.refused) 'compteur refusees selon la periode'
  $processed=@($filtered|Where-Object {$_.decidedAt})
  if($processed.Count -gt 0){
    $hours=@($processed|ForEach-Object {([DateTimeOffset]::Parse([string]$_.decidedAt)-[DateTimeOffset]::Parse([string]$_.submittedAt)).TotalHours})
    $avg=($hours|Measure-Object -Average).Average
    Assert-Test ([math]::Abs($avg-[double]$stats.averageHours) -lt 0.00001) 'delai moyen verifie'
  }else{Assert-Test ($null -eq $stats.averageHours) 'pas de delai moyen sans demande traitee'}

  $emptyStats=Invoke-RestMethod -Uri "$base/advisor/dashboard?from=1970-01-01&to=1970-01-01" -Headers $ha -TimeoutSec 20
  Assert-Test ($emptyStats.pending -eq 0 -and $emptyStats.accepted -eq 0 -and $emptyStats.refused -eq 0 -and $null -eq $emptyStats.averageHours) 'la periode sans depot retourne des compteurs nuls'
  Write-Host '=== 4. NOTIFICATION DIFFEREE ==='
  $request=Invoke-RestMethod -Method Post -Uri $base -Headers $hc -ContentType 'application/json' -Body (@{amount=2345;duration=7;requestId=[guid]::NewGuid().ToString()}|ConvertTo-Json -Compress) -TimeoutSec 20
  $ref=[string]$request.reference
  Assert-Test ($ref -match '^CR-[0-9a-fA-F-]{36}$') 'reference de la demande de test valide'
  Write-Host "Demande fictive supplementaire : $ref"
  Wait-Until { $row=& docker compose exec -T credit-db psql -U ebank -d credits -At -c "select count(*) from credit_outbox where reference='$ref' and topic='credit.created' and published_at is not null;"; return ($LASTEXITCODE -eq 0 -and (($row -join '').Trim()) -eq '1') } 90 'evenement credit.created publie dans Kafka'
  $ha=@{Authorization='Bearer '+(Get-Token 'conseiller')}
  & docker compose stop notificationservice
  if($LASTEXITCODE -ne 0){throw 'Arret du consommateur impossible.'}
  try{
    $decision=Invoke-RestMethod -Method Post -Uri "$base/advisor/$ref/decision" -Headers $ha -ContentType 'application/json' -Body (@{status='REFUSED';reason='Test technique Kafka - donnees fictives'}|ConvertTo-Json -Compress) -TimeoutSec 20
    Assert-Test ($decision.status -eq 'REFUSED') 'decision enregistree pendant arret du consommateur'
    Check-Status 409 POST "$base/advisor/$ref/decision" $ha @{status='ACCEPTED';reason='Test decision definitive'}
    $count=& docker compose exec -T notification-db psql -U ebank -d notifications -At -c "select count(*) from notification where reference='$ref';"
    if($LASTEXITCODE -ne 0){throw 'Lecture de notification-db impossible.'}
    Assert-Test ((($count -join '').Trim()) -eq '0') 'aucune notification avant reprise du consommateur'
    $script:publishedEvent=$null
    Wait-Until { $row=& docker compose exec -T credit-db psql -U ebank -d credits -At -c "select reference || '|' || payload from credit_outbox where reference='$ref' and topic='credit.decided' and published_at is not null;"; if($LASTEXITCODE -eq 0 -and $row){$script:publishedEvent=($row -join '').Trim();return $true};return $false } 90 'evenement credit.decided publie dans Kafka'
  }finally{
    & docker compose start notificationservice
    if($LASTEXITCODE -ne 0){Write-Warning 'Redemarrez notificationservice manuellement.'}
  }
  $hc=@{Authorization='Bearer '+(Get-Token 'client1')}
  Wait-Until {try{$n=@((Invoke-RestMethod -Uri $noticeUrl -Headers $hc -TimeoutSec 5)|Where-Object {$_.reference -eq $ref});return ($n.Count -eq 1)}catch{return $false}} 120 'notification recuperee apres redemarrage'

  Write-Host '=== 5. REJEU ET IDEMPOTENCE ==='
  $split=$script:publishedEvent.IndexOf('|')
  Assert-Test ($split -gt 0) 'evenement Kafka avec cle reference'
  $payload=$script:publishedEvent.Substring($split+1)|ConvertFrom-Json
  $eid=[string]$payload.eventId
  Assert-Test ($eid -match '^[0-9a-fA-F-]{36}$') 'eventId unique valide'
  $script:publishedEvent | & docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic credit.decided --property parse.key=true --property 'key.separator=|'
  if($LASTEXITCODE -ne 0){throw 'Rejeu Kafka impossible.'}
  Wait-Until { $rows=@(& docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 --describe --group credit-notifications-v1 2>$null|Where-Object {$_ -match '^\s*credit-notifications-v1\s+credit\.decided\s+\d+\s+'}); if($LASTEXITCODE -ne 0 -or $rows.Count -lt 3){return $false};return (@($rows|Where-Object {$_ -notmatch '^\s*credit-notifications-v1\s+credit\.decided\s+\d+\s+\d+\s+\d+\s+0\s'}).Count -eq 0) } 90 'consommateur a rattrape le rejeu'
  $count=& docker compose exec -T notification-db psql -U ebank -d notifications -At -c "select count(*) from notification where event_id='$eid';"
  Assert-Test ($LASTEXITCODE -eq 0 -and (($count -join '').Trim()) -eq '1') 'aucun doublon pour le meme eventId'
  $hc=@{Authorization='Bearer '+(Get-Token 'client1')}
  $after=@((Invoke-RestMethod -Uri $noticeUrl -Headers $hc -TimeoutSec 20)|Where-Object {$_.reference -eq $ref})
  Assert-Test ($after.Count -eq 1) 'une seule notification visible pour le client'
  Write-Host 'TOUS LES TESTS API, FILTRE, KAFKA ET NOTIFICATIONS ONT REUSSI.' -ForegroundColor Green
}finally{Pop-Location}

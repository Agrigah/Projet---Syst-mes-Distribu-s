# Diagnostic and replay of actual committed credit decisions (no fabricated notifications).
param([int]$WaitSeconds = 120)
$ErrorActionPreference = 'Stop'
$utf8 = [System.Text.UTF8Encoding]::new($false)
$previousOutputEncoding = $OutputEncoding
$OutputEncoding = $utf8
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    function Docker-Checked {
        param([string[]]$DockerArgs)
        $result = & docker @DockerArgs
        if ($LASTEXITCODE -ne 0) { throw "Docker command failed: docker $($DockerArgs -join ' ')" }
        return $result
    }
    function Sql-Rows([string]$Service, [string]$Database, [string]$Sql) {
        @(Docker-Checked @('compose','exec','-T',$Service,'psql','-X','-v','ON_ERROR_STOP=1','-U','ebank','-d',$Database,'-A','-t','-c',$Sql)) |
            ForEach-Object { $_.Trim() } | Where-Object { $_ }
    }
    function Notification-Ids {
        @(Sql-Rows 'notification-db' 'notifications' 'select event_id::text from notification;')
    }

    Write-Host '=== 1. Start and inspect the required services ==='
    & docker compose up -d --wait --wait-timeout 420 kafka credit-db notification-db
    if ($LASTEXITCODE -ne 0) {
        & docker compose logs --tail=80 kafka-init kafka credit-db notification-db
        throw 'Kafka or PostgreSQL is not healthy. See the service logs above.'
    }
    & docker compose up -d creditservice notificationservice
    if ($LASTEXITCODE -ne 0) { throw 'Could not start creditservice or notificationservice.' }
    & docker compose ps kafka credit-db notification-db creditservice notificationservice

    Write-Host '=== 2. Check the durable outbox ==='
    $counts = Sql-Rows 'credit-db' 'credits' "select 'treated=' || count(*) from credit_request where status in ('ACCEPTED','REFUSED') union all select 'decision_events=' || count(*) from credit_outbox where topic='credit.decided' union all select 'unpublished_events=' || count(*) from credit_outbox where published_at is null;"
    $counts | ForEach-Object { Write-Host $_ }

    # Base64 keeps the original UTF-8 payload intact across the Windows terminal.
    # All rows originate from persisted decisions; the original UUID is preserved.
    $query = @'
select o.event_id::text || '|' || o.reference || '|' ||
       replace(encode(convert_to(o.payload,'UTF8'),'base64'),chr(10),'')
from credit_outbox o join credit_request c on c.reference=o.reference
where o.topic='credit.decided' and c.status in ('ACCEPTED','REFUSED')
order by o.created_at;
'@
    $rows = @(Sql-Rows 'credit-db' 'credits' $query)
    if ($rows.Count -eq 0) {
        Write-Warning 'No persisted credit decision event was found. Nothing was replayed; investigate the outbox before creating any test decision.'
        return
    }

    $received = @(Notification-Ids)
    $missing = @()
    foreach ($row in $rows) {
        $parts = $row.Split('|',3)
        if ($parts.Count -ne 3 -or $parts[0] -notmatch '^[0-9a-fA-F-]{36}$' -or $parts[1] -notmatch '^CR-[0-9a-fA-F-]{36}$') {
            throw 'Unexpected outbox row format; replay stopped.'
        }
        $payload = $utf8.GetString([Convert]::FromBase64String($parts[2]))
        $event = $payload | ConvertFrom-Json
        if ($event.eventId -ne $parts[0] -or $event.type -ne 'credit.decided' -or $event.credit.reference -ne $parts[1] -or $event.credit.status -notin @('ACCEPTED','REFUSED') -or [string]::IsNullOrWhiteSpace([string]$event.credit.clientId) -or [string]::IsNullOrWhiteSpace([string]$event.credit.reason)) {
            throw 'Invalid persisted event; replay stopped.'
        }
        if ($parts[0] -notin $received) { $missing += [pscustomobject]@{ Id=$parts[0]; Line=($parts[1]+'|'+$payload) } }
    }
    Write-Host "Existing decision events: $($rows.Count); missing notifications: $($missing.Count)"
    if ($missing.Count -eq 0) { Write-Host 'All persisted decision events already have a notification.'; return }

    Write-Host '=== 3. Republish missing events with their original Kafka keys and IDs ==='
    & docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --create --if-not-exists --topic credit.decided --partitions 3 --replication-factor 1
    if ($LASTEXITCODE -ne 0) { throw 'Cannot access Kafka decision topic.' }
    $missing.Line | & docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic credit.decided --property parse.key=true --property 'key.separator=|' --producer-property acks=all
    if ($LASTEXITCODE -ne 0) { throw 'Kafka replay failed.' }

    Write-Host '=== 4. Wait for the real notification consumer ==='
    $deadline = (Get-Date).AddSeconds($WaitSeconds)
    do {
        $received = @(Notification-Ids)
        $remaining = @($missing | Where-Object { $_.Id -notin $received })
        if ($remaining.Count -eq 0) {
            Write-Host "SUCCESS: $($missing.Count) missing notifications recovered via Kafka. Refresh Angular." -ForegroundColor Green
            return
        }
        Start-Sleep -Seconds 3
    } while ((Get-Date) -lt $deadline)
    Write-Warning "$($remaining.Count) notifications are still missing after the replay. Inspect the consumer logs."
    & docker compose logs --tail=80 notificationservice
    & docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 --describe --group credit-notifications-v1
    throw 'Recovery incomplete. No database rows or Kafka offsets were deleted.'
} finally {
    Pop-Location
    $OutputEncoding = $previousOutputEncoding
}

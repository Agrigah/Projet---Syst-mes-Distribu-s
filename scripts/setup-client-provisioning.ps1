$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$settings=@{}
Get-Content -LiteralPath (Join-Path $root '.env') | ForEach-Object {
  if($_ -match '^([A-Z0-9_]+)=(.*)$'){$settings[$Matches[1]]=$Matches[2].Trim()}
}
$secret=$settings['PROVISIONER_CLIENT_SECRET']
if([string]::IsNullOrWhiteSpace($secret)){throw 'PROVISIONER_CLIENT_SECRET absent dans .env'}
$base='http://localhost:8080'
try {
  $token=(Invoke-RestMethod -Method POST -Uri "$base/realms/master/protocol/openid-connect/token" -ContentType 'application/x-www-form-urlencoded' -Body @{
    grant_type='password'; client_id='admin-cli'; username='admin'; password=$settings['KEYCLOAK_ADMIN_PASSWORD']
  } -TimeoutSec 20).access_token
}catch{throw 'Connexion administrateur Keycloak impossible. Verifiez KEYCLOAK_ADMIN_PASSWORD dans .env et le port 8080.'}
$headers=@{Authorization="Bearer $token"}
$api="$base/admin/realms/ebank"
function Rest([string]$method,[string]$suffix,$obj=$null){
  $params=@{Method=$method;Uri="$api/$suffix";Headers=$headers;TimeoutSec=20;ErrorAction='Stop'}
  if($null -ne $obj){$params.ContentType='application/json';$params.Body=ConvertTo-Json -InputObject $obj -Depth 10 -Compress}
  Invoke-RestMethod @params
}
$client=@((Rest GET 'clients?clientId=ebank-customer-provisioner')|Where-Object {$_.clientId -eq 'ebank-customer-provisioner'})
$config=@{clientId='ebank-customer-provisioner';enabled=$true;publicClient=$false;secret=$secret;serviceAccountsEnabled=$true;standardFlowEnabled=$false;directAccessGrantsEnabled=$false;protocol='openid-connect';fullScopeAllowed=$true}
if($client.Count -eq 0){
  Rest POST 'clients' $config | Out-Null
  $client=@((Rest GET 'clients?clientId=ebank-customer-provisioner')|Where-Object {$_.clientId -eq 'ebank-customer-provisioner'})
}elseif($client.Count -eq 1){
  Rest PUT "clients/$($client[0].id)" $config | Out-Null
}
if($client.Count -ne 1){throw 'Client technique introuvable ou ambigu.'}
$id=$client[0].id
$serviceAccount=Rest GET "clients/$id/service-account-user"
$management=@((Rest GET 'clients?clientId=realm-management')|Where-Object {$_.clientId -eq 'realm-management'})
if($management.Count -ne 1){throw 'Client realm-management introuvable.'}
$managementId=$management[0].id
$roles=@(Rest GET "clients/$managementId/roles/manage-users"; Rest GET "clients/$managementId/roles/view-realm")
Rest POST "users/$($serviceAccount.id)/role-mappings/clients/$managementId" $roles | Out-Null
# Validate that the confidential client can obtain its own token and read only its intended role.
$technical=(Invoke-RestMethod -Method POST -Uri "$base/realms/ebank/protocol/openid-connect/token" -ContentType 'application/x-www-form-urlencoded' -Body @{grant_type='client_credentials';client_id='ebank-customer-provisioner';client_secret=$secret} -TimeoutSec 20).access_token
$role=Invoke-RestMethod -Uri "$api/roles/CLIENT" -Headers @{Authorization="Bearer $technical"} -TimeoutSec 20
if($role.name -ne 'CLIENT'){throw 'Le role CLIENT est inaccessible.'}
Write-Host 'OK : compte technique Keycloak configure. Les utilisateurs existants sont conserves.' -ForegroundColor Green

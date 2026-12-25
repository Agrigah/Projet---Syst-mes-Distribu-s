$ErrorActionPreference = 'Stop'
$base = 'http://localhost:9999/api/credits'
function Get-Token($user) {
  (Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/realms/ebank/protocol/openid-connect/token' -Body @{client_id='ebank-demo-cli';grant_type='password';username=$user;password='Demo123!'}).access_token
}
function Check-Status($expected,$method,$url,$headers,$body) {
  $args = @{Method=$method;Uri=$url;Headers=$headers;ErrorAction='Stop'}
  if($null -ne $body){$args.Body=$body;$args.ContentType='application/json'}
  $actual=200
  try { $null=Invoke-RestMethod @args } catch { if ($_.Exception.Response) {$actual=[int]$_.Exception.Response.StatusCode} else {throw} }
  if ($actual -ne $expected){throw "Attendu $expected, obtenu $actual : $url"}
  Write-Host "OK HTTP $actual $method $url"
}
$h1=@{Authorization='Bearer '+(Get-Token 'client1')}
$h2=@{Authorization='Bearer '+(Get-Token 'client2')}
$ha=@{Authorization='Bearer '+(Get-Token 'conseiller')}
$payload=@{amount=12345;duration=12;requestId=[guid]::NewGuid().ToString()}|ConvertTo-Json
$c=Invoke-RestMethod -Uri $base -Method Post -Headers $h1 -ContentType 'application/json' -Body $payload
$retry=Invoke-RestMethod -Uri $base -Method Post -Headers $h1 -ContentType 'application/json' -Body $payload
if($retry.reference -ne $c.reference){throw 'Dépôt dupliqué'}
$ref=$c.reference
$decision=@{status='ACCEPTED';reason='Test local'}|ConvertTo-Json
Check-Status 401 GET $base @{} $null
Check-Status 200 GET "$base/$ref" $h1 $null
Check-Status 404 GET "$base/$ref" $h2 $null
Check-Status 403 GET "$base/advisor/dashboard" $h1 $null
Check-Status 403 POST "$base/advisor/$ref/decision" $h1 $decision
Check-Status 403 POST $base $ha $payload
Check-Status 200 POST "$base/advisor/$ref/decision" $ha $decision
Check-Status 409 POST "$base/advisor/$ref/decision" $ha $decision
Write-Host 'Tests API réussis.'

param([switch]$SkipInfrastructure)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$runtime=Join-Path $root '.coursework-runtime'
New-Item -ItemType Directory -Force $runtime | Out-Null
if(-not $SkipInfrastructure){
 & docker compose -f (Join-Path $root 'deploy/coursework/compose.yml') up -d --wait --wait-timeout 180
 if($LASTEXITCODE -ne 0){throw 'Infrastructure startup failed'}
 $graph=Join-Path $root 'deploy/coursework/compose-assignment9-10.yml'
 & docker compose -f $graph up -d --wait neo4j
 if($LASTEXITCODE){throw 'Neo4j startup failed'}
 $pass=$env:NEO4J_PASSWORD ?? 'coursework-graph-local'
 & docker compose -f $graph exec -T neo4j cypher-shell -u neo4j -p $pass -f /coursework/01-init-recommendations.cypher
 if($LASTEXITCODE){throw 'Graph initialization failed'}

 # Apply to existing volumes too. Never reset an existing stock balance.
 Get-Content (Join-Path $root 'deploy/coursework/books11.sql') -Raw -Encoding utf8 |
   docker compose -f (Join-Path $root 'deploy/coursework/compose.yml') exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4'
 if($LASTEXITCODE){throw 'Catalog migration failed. Check book IDs 10-12 for conflicts.'}

 & docker compose -f (Join-Path $root 'deploy/coursework/compose-assignment11.yml') up -d
 if($LASTEXITCODE){throw 'Milvus startup failed'}
 $milvusReady=$false
 foreach($attempt in 1..60){
  try {
   $response=Invoke-RestMethod http://localhost:19530/v2/vectordb/collections/list -Method Post -ContentType application/json -Body '{}' -TimeoutSec 3
   if($response.code -eq 0){$milvusReady=$true;break}
  } catch {}
  Start-Sleep 2
 }
 if(!$milvusReady){throw 'Milvus not ready'}
}
$runner=(Get-Process -Id $PID).Path
$cmd=Join-Path $env:SystemRoot 'System32\cmd.exe'
$run=Join-Path $PSScriptRoot 'run-coursework-service.ps1'
foreach($name in 'inventory','orders','gateway'){
 $port=switch($name){inventory{8081} orders{8080} gateway{8088}}
 # Idempotent: if the service already listens, skip it instead of throwing.
 # This lets the same start command be re-run safely when services are already up.
 if(Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue){Write-Host "$name already listening on $port; skipping"; continue}
 $log=Join-Path $runtime "$name.log"
 $commandLine='"'+$cmd+'" /c ""'+$runner+'" -NoProfile -ExecutionPolicy Bypass -File "'+$run+'" -Service '+$name+' > "'+$log+'" 2>&1"'
 $created=Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{CommandLine=$commandLine; CurrentDirectory=(Join-Path $root 'bookstore-backend')}
 if($created.ReturnValue -ne 0){throw "Failed to start $name (WMI return $($created.ReturnValue))"}
 $processId=$created.ProcessId
 $processId | Set-Content (Join-Path $runtime "$name.pid")
 Write-Host "Starting $name (PID $processId), log: $log"
 $ready=$false
 for($attempt=0;$attempt -lt 90;$attempt++){
  if(Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue){$ready=$true;break}
  if(-not (Get-CimInstance Win32_Process -Filter "ProcessId=$processId" -ErrorAction SilentlyContinue)){throw "$name failed; see $log"}
  Start-Sleep -Seconds 2
 }
 if(-not $ready){throw "$name startup timeout; inspect $log"}
}
Write-Host 'Bookstore API: http://localhost:8080 (recommendations and semantic search). Gateway: http://localhost:8088'

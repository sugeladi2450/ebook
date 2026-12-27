param([switch]$StopInfrastructure)
$root=Split-Path $PSScriptRoot -Parent
$runtime=Join-Path $root '.coursework-runtime'
function Stop-OwnedTree([int]$processId){
 $children=Get-CimInstance Win32_Process -Filter "ParentProcessId=$processId"
 foreach($child in $children){Stop-OwnedTree $child.ProcessId}
 Stop-Process -Id $processId -ErrorAction SilentlyContinue
}
foreach($name in 'frontend','gateway','orders','inventory'){
 $file=Join-Path $runtime "$name.pid"
 if(Test-Path $file){
  $processId=[int](Get-Content $file)
  $proc=Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
  if($proc -and $proc.CommandLine -like '*run-coursework-service.ps1*'){Stop-OwnedTree $processId}
  Remove-Item -LiteralPath $file
 }
}
if($StopInfrastructure){
 foreach($cfg in 'compose-assignment11.yml','compose-assignment9-10.yml','compose.yml'){
  & docker compose -f (Join-Path $root "deploy/coursework/$cfg") stop
  if($LASTEXITCODE){throw "Could not stop $cfg"}
 }
}

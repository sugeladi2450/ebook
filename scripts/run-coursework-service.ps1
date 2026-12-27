param([ValidateSet('orders','inventory','gateway','frontend')][string]$Service)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if($Service -eq 'frontend'){
 Set-Location (Join-Path $root 'bookstore-frontend')
 if(!(Test-Path 'node_modules/vite/bin/vite.js')){
  & npm.cmd ci
  if($LASTEXITCODE){throw 'npm ci failed'}
 }
 $env:VITE_API_BASE_URL='http://localhost:8088'
 $env:CI='true'
 & node node_modules/vite/bin/vite.js --port 5173 --strictPort
 exit $LASTEXITCODE
}
$java=(Get-Command java).Source
$version=(Get-Item $java).VersionInfo.ProductVersion
$major=[int]($version.Split('.')[0])
if($major -lt 21){throw "JDK 21+ required; found $version at $java"}
$env:JAVA_HOME=Split-Path (Split-Path $java -Parent) -Parent
$env:JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true -Djdk.net.unixdomain.tmpdir=C:/Windows/Temp"
$module=switch($Service){orders{'bookstore-backend'} inventory{'inventory-service'} gateway{'gateway-service'}}
Set-Location (Join-Path $root 'bookstore-backend')
$argsList=@('-s', '../deploy/coursework/maven-settings.xml','-f',"../$module/pom.xml",'-q','-Dmaven.test.skip=true','spring-boot:run')
if($Service -eq 'orders') {
 $argsList+='-Dspring-boot.run.profiles=coursework'
 $modelDir=$env:EMBEDDING_MODEL_DIR ?? (Join-Path $root '.models/bge-small-zh-v1.5')
 if(Test-Path (Join-Path $modelDir 'tokenizer.json')){
  $env:SEMANTIC_SEED='true'
 } else {Write-Warning "Semantic search disabled: BGE model missing at $modelDir"}
}
& .\mvnw.cmd @argsList
exit $LASTEXITCODE

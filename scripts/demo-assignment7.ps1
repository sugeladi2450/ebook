#requires -Version 7.0
<#
.SYNOPSIS
  作业7 演示 Redis 缓存保护和 Spring Cloud Gateway 限流。
#>
param(
  [string]$RedisContainer = 'ebook-coursework-redis-1',
  [string]$DirectUrl = 'http://localhost:8080',
  [string]$GatewayUrl = 'http://localhost:8088'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
function Write-Step([string]$text) { Write-Host "`n=== $text ===" -ForegroundColor Cyan }
function Invoke-Redis([string[]]$Command) {
  $reply = & docker exec $RedisContainer redis-cli --raw @Command
  if ($LASTEXITCODE -ne 0) { throw 'Redis 命令执行失败' }
  return $reply
}
function Invoke-Load([string]$Url,[int]$Count) {
  $script = @'
const [url, count] = process.argv.slice(1);
Promise.all(Array.from({length:Number(count)},(_,i)=>fetch(url).then(r=>({request:i+1,status:r.status}))))
 .then(responses=>console.log(JSON.stringify({responses,counts:responses.reduce((a,r)=>(a[r.status]=(a[r.status]||0)+1,a),{})})))
 .catch(error=>{console.error(error);process.exitCode=1;});
'@
  $json = & node -e $script $Url $Count
  if ($LASTEXITCODE -ne 0) { throw '并发请求失败' }
  return ($json | ConvertFrom-Json)
}
Write-Step '1. 提升缓存版本并重置业务回源计数'
$version = Invoke-Redis @('INCR','book:version')
Invoke-Redis @('DEL','book:metrics:dbLoads') | Out-Null
"当前缓存版本=$version；旧版本等待 TTL 过期，不删除正在使用的锁"
Write-Step '2. 25 并发查详情，直连后端隔离网关限流'
$detail = Invoke-Load "$DirectUrl/api/books/1" 25
$detail.counts | ConvertTo-Json -Compress
$loads = [int](Invoke-Redis @('GET','book:metrics:dbLoads'))
"dbLoads=$loads"
if ($detail.counts.'200' -ne 25 -or $loads -ne 1) { throw '详情缓存单次回源验证失败' }
Write-Step '3. 15 并发查不存在的图书，核对空值与动态键'
$missing = Invoke-Load "$DirectUrl/api/books/999999" 15
$missing.counts | ConvertTo-Json -Compress
$loads = [int](Invoke-Redis @('GET','book:metrics:dbLoads'))
$key = "book:detail:${version}:999999"
$value = Invoke-Redis @('GET',$key)
$ttl = [int](Invoke-Redis @('TTL',$key))
"dbLoads=$loads；key=$key；value=$value；TTL=$ttl 秒"
if ($missing.counts.'404' -ne 15 -or $loads -ne 2 -or $value -ne '__NULL__' -or $ttl -le 0) {
  throw '空值缓存验证失败'
}
Write-Step '4. 30 并发走网关，逐项展示 HTTP 状态'
Start-Sleep -Seconds 2
$limited = Invoke-Load "$GatewayUrl/api/books/1" 30
$limited.responses | Format-Table -AutoSize
$limited.counts | ConvertTo-Json -Compress
if (-not ($limited.responses | Where-Object status -eq 429)) { throw '本轮没有触发429' }
if ($limited.responses | Where-Object { $_.status -notin @(200,429) }) { throw '出现200/429之外的意外状态' }
'PASS 缓存单次回源、空值防穿透和 HTTP 429 限流均通过'
'令牌桶容量5、每秒补充5个令牌，所有图书详情共享；具体200/429数量以本轮结果为准。'

#requires -Version 7.0
<#
.SYNOPSIS
  作业5 演示：Kafka 异步下单 + SSE 实时回调。

.DESCRIPTION
  自动完成：登录 -> 准备购物车 -> POST /api/orders 计时 -> 立即订阅 SSE ->
  打印 queued/result 事件及时间线。用 HttpClient 避免 Invoke-WebRequest 的安全提示，
  时间线可清楚对比 202 返回时间与后台处理完成时间（非阻塞）。

.EXAMPLE
  pwsh -NoProfile -File scripts/demo-assignment5.ps1

.EXAMPLE
  pwsh -NoProfile -File scripts/demo-assignment5.ps1 -SimulateFailure
#>
param(
  [string]$BaseUrl = 'http://localhost:8088',
  [string]$Username = 'coursework',
  [string]$Password = 'admin123',
  [string]$MysqlContainer = 'ebook-coursework-mysql-1',
  [string]$MysqlRootPassword = 'coursework123',
  [switch]$SimulateFailure
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8

function Write-Step([string]$text) { Write-Host "`n=== $text ===" -ForegroundColor Cyan }

function Invoke-Mysql([string]$sql) {
  $out = & docker exec $MysqlContainer mysql -uroot "-p$MysqlRootPassword" -N -e $sql 2>$null
  if ($LASTEXITCODE -ne 0) { throw "mysql 执行失败: $sql" }
  return ($out | Where-Object { $_ -ne '' } | Select-Object -First 1)
}

$http = [System.Net.Http.HttpClient]::new()
$http.Timeout = [TimeSpan]::FromSeconds(60)

# ---------- 1. 登录 ----------
Write-Step '1. 登录'
$loginBody = @{ username = $Username; password = $Password } | ConvertTo-Json -Compress
$loginResp = $http.PostAsync(
  "$BaseUrl/api/auth/login",
  [System.Net.Http.StringContent]::new($loginBody, [Text.Encoding]::UTF8, 'application/json')
).GetAwaiter().GetResult()
$loginText = $loginResp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
if (-not $loginResp.IsSuccessStatusCode) { throw "登录失败 HTTP $([int]$loginResp.StatusCode): $loginText" }
$login = $loginText | ConvertFrom-Json
$token = $login.token
$userId = $login.user.id
$http.DefaultRequestHeaders.Authorization =
  [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $token)
Write-Host "用户 $Username (id=$userId) 登录成功" -ForegroundColor Green

# ---------- 2. 准备购物车 ----------
Write-Step '2. 准备购物车记录（本机 MySQL）'
$cartId = Invoke-Mysql @"
INSERT INTO ebook_orders.cart_item(user_id,book_id,number) VALUES($userId,1,2)
ON DUPLICATE KEY UPDATE number=2, id=LAST_INSERT_ID(id);
SELECT LAST_INSERT_ID();
"@
$addressId = Invoke-Mysql "SELECT id FROM ebook_orders.shipping_address WHERE user_id=$userId ORDER BY id LIMIT 1;"
if (-not $addressId) { throw "用户 $userId 没有收货地址" }
Write-Host "cartItemId=$cartId  shippingAddressId=$addressId" -ForegroundColor Green

# ---------- 3. 提交订单（计时） ----------
Write-Step '3. POST /api/orders（只等 Kafka 确认，不等业务处理）'
$orderBody = @{
  userId            = [int]$userId
  shippingAddressId = [int]$addressId
  cartItemIds       = @([int]$cartId)
} | ConvertTo-Json -Compress

$postUrl = "$BaseUrl/api/orders"
if ($SimulateFailure) {
  $postUrl += '?simulateFailure=true'
}

$clock = [Diagnostics.Stopwatch]::StartNew()
$accepted = $http.PostAsync(
  $postUrl,
  [System.Net.Http.StringContent]::new($orderBody, [Text.Encoding]::UTF8, 'application/json')
).GetAwaiter().GetResult()
$acceptedText = $accepted.Content.ReadAsStringAsync().GetAwaiter().GetResult()
if ([int]$accepted.StatusCode -ne 202) { throw "下单未被接受 HTTP $([int]$accepted.StatusCode): $acceptedText" }
$httpMs = $clock.ElapsedMilliseconds

Write-Host ("HTTP {0}  {1} ms" -f [int]$accepted.StatusCode, $httpMs) -ForegroundColor Yellow
$acceptedText
$job = $acceptedText | ConvertFrom-Json

# ---------- 4. 立即订阅 SSE ----------
Write-Step "4. GET /api/orders/$($job.id)/stream"
$sseReq = [System.Net.Http.HttpRequestMessage]::new(
  [System.Net.Http.HttpMethod]::Get, "$BaseUrl$($job.streamUrl)")
$sseResp = $http.SendAsync(
  $sseReq, [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead
).GetAwaiter().GetResult()
if (-not $sseResp.IsSuccessStatusCode) { throw "SSE 连接失败 HTTP $([int]$sseResp.StatusCode)" }
Write-Host ("HTTP {0} Content-Type: {1}" -f [int]$sseResp.StatusCode, $sseResp.Content.Headers.ContentType)

$reader = [System.IO.StreamReader]::new($sseResp.Content.ReadAsStreamAsync().GetAwaiter().GetResult())
$sseClock = [Diagnostics.Stopwatch]::StartNew()
$resultLine = $null
try {
  while ($null -ne ($line = $reader.ReadLine())) {
    if ($line -eq '') { continue }
    Write-Host ("[{0,5} ms] {1}" -f $sseClock.ElapsedMilliseconds, $line)
    if ($line.StartsWith('data:')) {
      $json = $line.Substring(5).Trim()
      try {
        $evt = $json | ConvertFrom-Json
        if ($evt.status -in @('SUCCEEDED', 'FAILED')) { $resultLine = $evt }
      } catch { }
    }
  }
} finally {
  $reader.Dispose(); $sseResp.Dispose()
}
$sseMs = $sseClock.ElapsedMilliseconds

# ---------- 5. 汇总 ----------
Write-Step '5. 时间线汇总'
if (-not $resultLine) { throw '未收到最终结果事件' }
Write-Host ("HTTP 202 返回：        {0,6} ms  (status={1})" -f $httpMs, $job.status)
Write-Host ("SSE result 到达：      {0,6} ms  (status={1})" -f $sseMs, $resultLine.status)
Write-Host ("排队 ID：               {0}" -f $job.id)
if ($resultLine.order) { Write-Host ("订单 ID：               {0}" -f $resultLine.order.id) }
if ($resultLine.error) { Write-Host ("失败原因：              {0}" -f $resultLine.error) -ForegroundColor Red }
Write-Host ("结论：HTTP 接口在 {0} ms 就返回，业务在后台继续，结果由 SSE 推送。" -f $httpMs) -ForegroundColor Green

$http.Dispose()

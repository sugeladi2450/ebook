#requires -Version 7.0
<#
.SYNOPSIS
  作业6 使用同一个购物车下单接口验证正常提交和 Seata AT 异常回滚。
#>
param(
  [string]$BaseUrl = 'http://localhost:8088',
  [string]$Username = 'coursework',
  [string]$Password = 'admin123',
  [string]$MysqlContainer = 'ebook-coursework-mysql-1',
  [string]$MysqlRootPassword = 'coursework123'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
Set-StrictMode -Version Latest
function Write-Step([string]$text) { Write-Host "`n=== $text ===" -ForegroundColor Cyan }
function Invoke-Mysql([string]$sql) {
  $lines = @(& docker exec $MysqlContainer mysql -uroot "-p$MysqlRootPassword" -N -e $sql 2>$null)
  if ($LASTEXITCODE -ne 0) { throw 'MySQL 查询失败' }
  return ($lines | Where-Object { $_ -ne '' })
}
function Get-Snapshot {
  $json = Invoke-Mysql @"
SELECT JSON_OBJECT(
 'stock',(SELECT stock FROM ebook_inventory.inventory WHERE book_id=1),
 'user_orders',(SELECT COUNT(*) FROM ebook_orders.order_tbl WHERE user_id=$userId),
 'order_items',(SELECT COUNT(*) FROM ebook_orders.order_item i JOIN ebook_orders.order_tbl o ON o.id=i.order_id WHERE o.user_id=$userId));
"@
  return ($json | ConvertFrom-Json)
}
function Same-Snapshot($left,$right) {
  return ($left.stock -eq $right.stock -and $left.user_orders -eq $right.user_orders -and $left.order_items -eq $right.order_items)
}
Write-Step '1. 登录并查询本用户的收货地址'
$login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType 'application/json' `
  -Body (@{username=$Username; password=$Password} | ConvertTo-Json)
$userId = [long]$login.user.id
$headers = @{Authorization="Bearer $($login.token)"}
$addressId = Invoke-Mysql "SELECT id FROM ebook_orders.shipping_address WHERE user_id=$userId ORDER BY id LIMIT 1;"
if (-not $addressId) { throw '当前用户没有收货地址' }
"用户 $Username (id=$userId)，地址 $addressId"
function Submit-Checkout([string]$Route) {
  $cartId = Invoke-Mysql @"
INSERT INTO ebook_orders.cart_item(user_id,book_id,number) VALUES($userId,1,2)
ON DUPLICATE KEY UPDATE number=2, id=LAST_INSERT_ID(id);
SELECT LAST_INSERT_ID();
"@
  $body = @{userId=$userId; shippingAddressId=[long]$addressId; cartItemIds=@([long]$cartId)} | ConvertTo-Json
  Write-Host "POST $Route（图书 1，数量 2）"
  $httpStatus = 0
  $accepted = Invoke-RestMethod -Method Post -Uri "$BaseUrl$Route" `
    -Headers $headers -ContentType 'application/json' -Body $body -StatusCodeVariable httpStatus -TimeoutSec 25
  if ([int]$httpStatus -ne 202) { throw "预期 202，实际 $httpStatus" }
  Write-Host "HTTP 202 status=$($accepted.status) queueId=$($accepted.queueId)"
  $deadline = [DateTime]::UtcNow.AddSeconds(45)
  do {
    $result = Invoke-RestMethod -Uri "$BaseUrl/api/orders/$($accepted.id)/status" -Headers $headers -TimeoutSec 5
    if ($result.status -ne 'QUEUED') {
      Write-Host "最终状态=$($result.status)"
      return $result
    }
    Start-Sleep -Milliseconds 200
  } while ([DateTime]::UtcNow -lt $deadline)
  throw "订单处理超时，queueId=$($accepted.id)"
}

Write-Step '2. 正常下单前后对比'
$before = Get-Snapshot
if ($null -eq $before.stock -or $before.stock -lt 4) { throw '图书 1 至少需要 4 本库存，才能先购买 2 本再演示 2 本的扣减与回滚' }
'正常下单前'
$before | Format-Table -AutoSize
$success = Submit-Checkout '/api/orders'
if ($success.status -ne 'SUCCEEDED') {
  throw "正常下单失败：$($success | ConvertTo-Json -Compress)"
}
"订单 ID=$($success.order.id)"
$after = Get-Snapshot
'正常下单后'
$after | Format-Table -AutoSize
if ($after.stock -ne ($before.stock - 2) -or $after.user_orders -ne ($before.user_orders + 1) -or $after.order_items -ne ($before.order_items + 1)) {
  throw '正常下单后的库存、订单或明细变化不符合预期'
}
'PASS 库存减 2，本用户订单和明细各增 1'

Write-Step '3. 异常下单前后对比'
$before = Get-Snapshot
'模拟异常前'
$before | Format-Table -AutoSize
$result = Submit-Checkout '/api/orders?simulateFailure=true'
if ($result.status -ne 'FAILED' -or $result.error -notlike '*Simulated order failure*') {
  throw "未发生预期的模拟异常：$($result | ConvertTo-Json -Compress)"
}
"失败原因=$($result.error)"
$deadline = [DateTime]::UtcNow.AddSeconds(10)
do {
  $after = Get-Snapshot
  if (Same-Snapshot $before $after) { break }
  Start-Sleep -Milliseconds 200
} while ([DateTime]::UtcNow -lt $deadline)
'模拟异常后'
$after | Format-Table -AutoSize
if (-not (Same-Snapshot $before $after)) { throw '回滚前后快照不同，请检查是否有其他并发订单或回滚失败' }
'PASS 本用户订单、订单明细与库存均恢复'

Write-Step '4. 核对异常订单的 XID 日志'
$root = Split-Path $PSScriptRoot -Parent
$orderLog = Join-Path $root '.coursework-runtime/orders.log'
$inventoryLog = Join-Path $root '.coursework-runtime/inventory.log'
$saved = Select-String -Path $orderLog -SimpleMatch -Pattern "ORDER_SAVED queue=$($result.id) " | Select-Object -Last 1
if (-not $saved) { throw '未找到本次订单的 ORDER_SAVED 日志' }
$xid = [regex]::Match($saved.Line,'xid=([^\s]+)').Groups[1].Value
if (-not $xid) { throw '未能提取本次 XID' }
"本次 XID=$xid"
$pattern = [regex]::Escape($xid) + '(?![0-9])'
$orderLines = @(Select-String -Path $orderLog -Pattern $pattern | ForEach-Object Line)
$inventoryLines = @(Select-String -Path $inventoryLog -Pattern $pattern | ForEach-Object Line)
$orderLines
$inventoryLines
if (-not ($orderLines -match 'rollback status: Rollbacked')) { throw '缺少本次全局回滚成功日志' }
if (-not ($inventoryLines -match 'branch rollback success')) { throw '缺少本次库存分支回滚成功日志' }
'PASS 同一个 XID 的全局回滚与库存分支回滚均成功'

#requires -Version 7.0
<#
.SYNOPSIS
  作业8 演示：十万行复合索引 EXPLAIN 分析。
#>
param([string]$MysqlContainer = 'ebook-coursework-mysql-1')

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8

$root = Split-Path $PSScriptRoot -Parent
$sql = Join-Path $root 'scripts/sql/explain-assignment8.sql'
if (-not (Test-Path -LiteralPath $sql)) { throw "找不到 SQL 脚本: $sql" }

Write-Host "`n=== 执行 EXPLAIN 脚本 ===" -ForegroundColor Cyan
docker cp $sql "${MysqlContainer}:/tmp/explain.sql" | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'docker cp 失败' }
docker exec $MysqlContainer sh -c "mysql -uroot -pcoursework123 -t < /tmp/explain.sql"
if ($LASTEXITCODE -ne 0) { throw 'MySQL EXPLAIN 执行失败' }

Write-Host "`n=== 关注点 ===" -ForegroundColor Cyan
@'
1. exact_book_count = 100000，复合索引 idx_category_price(category,price) 存在
2. range + Using index condition：采用 ICP，但 title/description 仍需回表；此标记不量化减少次数
3. Using index：覆盖索引，所需列都在二级索引中
4. IGNORE INDEX 对照：type=ALL、key=NULL；rows 是估算，以本轮输出为准
5. EXPLAIN ANALYZE：区分估算 rows 与 actual rows，实际执行时间和统计值会变化
'@

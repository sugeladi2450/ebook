param(
    [string]$BaseUrl = "http://localhost:8080"
)

$status = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/v1/shopping-agent/knowledge/status"
$status | ConvertTo-Json -Depth 10

$payload = @{
    message = "我想要一本关于 Java 编程的书，另外如果买了不喜欢，拆了塑封还能退吗？"
} | ConvertTo-Json

$response = Invoke-RestMethod `
    -Method Post `
    -Uri "$BaseUrl/api/v1/shopping-agent/chat" `
    -ContentType "application/json; charset=utf-8" `
    -Body $payload

$response | ConvertTo-Json -Depth 20

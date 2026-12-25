# Usage (app running):  powershell -ExecutionPolicy Bypass -File .\test-mcp.ps1
$base = "https://food-ordering-agent-ak60.onrender.com"
$token = (Invoke-RestMethod "$base/api/eval/token" -Method Post -ContentType "application/json" `
  -Body '{"diet":"veg","allergens":["peanut"],"city":"Bengaluru","budget":500}').token
Write-Host "TOKEN: $token"
$file = Join-Path $env:TEMP "mcp.json"
$session = $null
function Send($json) {
  Set-Content -Path $file -Value $json -Encoding Ascii
  $a = @("-s","-i","$base/mcp","-H","Authorization: Bearer $token","-H","Content-Type: application/json",
         "-H","Accept: application/json, text/event-stream","--data-binary","@$file")
  if ($script:session) { $a += @("-H","Mcp-Session-Id: $script:session") }
  curl.exe @a
}
$init = Send '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"ps","version":"1"}}}'
$init
$session = ($init | Select-String -Pattern "^Mcp-Session-Id:\s*(\S+)").Matches[0].Groups[1].Value
Send '{"jsonrpc":"2.0","method":"notifications/initialized"}'
Send '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
Send '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"add_to_cart","arguments":{"dishId":"D0001"}}}'
Send '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"preview_order","arguments":{}}}'
Write-Host "`nExpect diet_violation:"
Send '{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"add_to_cart","arguments":{"dishId":"D0002"}}}'
Write-Host "`nExpect confirmation_invalid:"
Send '{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"place_order","arguments":{"confirmationId":"00000000-0000-0000-0000-000000000000"}}}'

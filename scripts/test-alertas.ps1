# Testes de alertas do notification-service (A, B, C, D e E) pela API HTTP do RabbitMQ.
# Pre-requisitos: RabbitMQ no ar, notification-service RODANDO em outro terminal (1 consumidor).
# Uso (na pasta notification-service):
#   powershell -ExecutionPolicy Bypass -File .\scripts\test-alertas.ps1
# Nenhuma senha e exibida. Usa productId 90001+ (fora do estoque real) e limpa as linhas ao final se o mysql estiver no PATH.

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

# --- le o .env (sem exibir valores) ---
$cfg = @{}
Get-Content (Join-Path $root ".env") | ForEach-Object {
    $l = $_.Trim()
    if ($l -and -not $l.StartsWith("#") -and $l.Contains("=")) {
        $k, $v = $l.Split("=", 2)
        $cfg[$k.Trim()] = $v.Trim()
    }
}
function Cfg($name, $default) { if ($cfg.ContainsKey($name) -and $cfg[$name]) { return $cfg[$name] } else { return $default } }

$user  = Cfg "RABBITMQ_USER" "adega_admin"
$pass  = Cfg "RABBITMQ_PASSWORD" ""
$vhost = Cfg "RABBITMQ_VHOST" "adega"
if (-not $pass) { throw "RABBITMQ_PASSWORD nao encontrado no .env" }

$base = "http://127.0.0.1:15672/api"
$auth = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${user}:${pass}"))
$headers = @{ Authorization = "Basic $auth" }

function Get-Queue($name) {
    return Invoke-RestMethod -Uri "$base/queues/$vhost/$name" -Headers $headers -Method Get
}

function Publish($payload) {
    $body = @{
        properties       = @{ content_type = "application/json" }
        routing_key      = "stock.below-minimum"
        payload          = $payload
        payload_encoding = "string"
    } | ConvertTo-Json -Depth 5
    $r = Invoke-RestMethod -Uri "$base/exchanges/$vhost/adega.stock.events/publish" `
        -Headers $headers -Method Post -ContentType "application/json" -Body $body
    if (-not $r.routed) { throw "Mensagem nao roteada: o notification-service ja subiu ao menos uma vez?" }
}

function Alert-Json($eventId, $productId, $name, $current, $min) {
    $o = [ordered]@{
        eventId = $eventId; productId = $productId; productName = $name
        currentQuantity = $current; minimumQuantity = $min
        occurredAt = (Get-Date).ToString("yyyy-MM-ddTHH:mm:ssK")
    }
    return ($o | ConvertTo-Json -Compress)
}

function Wait-Stats { Start-Sleep -Seconds 7 }   # a API de gerenciamento atualiza as estatisticas a cada ~5 s

$results = @()
function Record($test, $ok, $detail) {
    $script:results += [pscustomobject]@{ Teste = $test; Resultado = $(if ($ok) { "PASSOU" } else { "FALHOU" }); Detalhe = $detail }
}

# --- mysql opcional (verifica as linhas da trava) ---
$mysql = Get-Command mysql -ErrorAction SilentlyContinue
function Count-Rows($productId) {
    if (-not $mysql) { return $null }
    $env:MYSQL_PWD = (Cfg "DB_PASSWORD" "")
    $n = & mysql -u (Cfg "DB_USERNAME" "root") -N -B -e "SELECT COUNT(*) FROM notification_stock_alert_sent WHERE product_id=$productId AND reference_date=CURDATE()" adega_underground
    return [int]$n
}

# --- pre-condicao ---
$main = Get-Queue "notification.stock-alert"
Write-Host "Consumidores na fila principal: $($main.consumers)"
if ($main.consumers -lt 1) { throw "Nenhum consumidor. Suba o notification-service antes (run-local.ps1)." }
$dlq0 = (Get-Queue "notification.stock-alert.dlq").messages
Write-Host "Mensagens na DLQ antes dos testes: $dlq0"
Write-Host ""

$pid1 = 90001; $pid2 = 90002
if ($mysql) { Write-Host "mysql encontrado: as linhas da trava tambem serao verificadas." } else { Write-Host "mysql NAO esta no PATH: verifique as linhas da tabela manualmente (instrucoes no final)." }

# --- A: alerta critico (primeiro do dia para o produto) ---
Publish (Alert-Json ([guid]::NewGuid().ToString()) $pid1 "Produto Teste A" -2 10)
Wait-Stats
$m = Get-Queue "notification.stock-alert"; $d = (Get-Queue "notification.stock-alert.dlq").messages
$rows = Count-Rows $pid1
$okA = ($m.messages -eq 0) -and ($d -eq $dlq0) -and ($(if ($mysql) { $rows -eq 1 } else { $true }))
Record "A. Alerta critico (-2, min 10)" $okA "fila principal=$($m.messages) dlq=$d linhas na tabela=$(if ($mysql) { $rows } else { 'n/a' })"

# --- B: mesmo produto, mesmo dia, outro eventId ---
Publish (Alert-Json ([guid]::NewGuid().ToString()) $pid1 "Produto Teste A" -3 10)
Wait-Stats
$m = Get-Queue "notification.stock-alert"; $d = (Get-Queue "notification.stock-alert.dlq").messages
$rows = Count-Rows $pid1
$okB = ($m.messages -eq 0) -and ($d -eq $dlq0) -and ($(if ($mysql) { $rows -eq 1 } else { $true }))
Record "B. Segundo alerta do dia (nao envia)" $okB "fila principal=$($m.messages) dlq=$d linhas na tabela=$(if ($mysql) { $rows } else { 'n/a' })"

# --- C: JSON invalido -> DLQ direto ---
Publish "{isto nao e json"
Wait-Stats
$d = (Get-Queue "notification.stock-alert.dlq").messages
Record "C. JSON invalido vai para a DLQ" ($d -eq ($dlq0 + 1)) "dlq=$d (esperado $($dlq0 + 1))"

# --- D: evento sem productName -> DLQ direto ---
$semNome = '{"eventId":"' + [guid]::NewGuid().ToString() + '","productId":' + $pid2 + ',"currentQuantity":1,"minimumQuantity":5,"occurredAt":"' + (Get-Date).ToString("yyyy-MM-ddTHH:mm:ssK") + '"}'
Publish $semNome
Wait-Stats
$d = (Get-Queue "notification.stock-alert.dlq").messages
$m = Get-Queue "notification.stock-alert"
Record "D. Evento sem productName vai para a DLQ" (($d -eq ($dlq0 + 2)) -and ($m.messages -eq 0)) "dlq=$d (esperado $($dlq0 + 2)) fila principal=$($m.messages)"

# --- E: saldo acima do minimo -> ignorado, sem DLQ ---
Publish (Alert-Json ([guid]::NewGuid().ToString()) $pid2 "Produto Teste E" 100 10)
Wait-Stats
$d = (Get-Queue "notification.stock-alert.dlq").messages
$m = Get-Queue "notification.stock-alert"
$rows2 = Count-Rows $pid2
$okE = ($m.messages -eq 0) -and ($d -eq ($dlq0 + 2)) -and ($(if ($mysql) { $rows2 -eq 0 } else { $true }))
Record "E. Saldo acima do minimo e ignorado" $okE "fila principal=$($m.messages) dlq=$d linhas para o produto=$(if ($mysql) { $rows2 } else { 'n/a' })"

# --- limpeza das linhas de teste ---
if ($mysql) {
    $env:MYSQL_PWD = (Cfg "DB_PASSWORD" "")
    & mysql -u (Cfg "DB_USERNAME" "root") -e "DELETE FROM notification_stock_alert_sent WHERE product_id >= 90000" adega_underground
    Write-Host "Linhas de teste (product_id >= 90000) removidas."
}

Write-Host ""
$results | Format-Table -AutoSize -Wrap
Write-Host "As 2 mensagens novas na DLQ (C e D) sao esperadas. Para esvaziar: painel > Queues > notification.stock-alert.dlq > Purge."
Write-Host ""
Write-Host "No terminal do notification-service devem ter aparecido, nesta ordem:"
Write-Host "  A: email_sent provider=stub ... [CRITICO] Estoque negativo...   e   result=SENT"
Write-Host "  B: stock_alert_already_registered ...                          e   result=ALREADY_SENT_TODAY"
Write-Host "  C: stock_alert_invalid_payload destination=dlq"
Write-Host "  D: stock_alert_invalid_event destination=dlq"
Write-Host "  E: result=IGNORED_ABOVE_MINIMUM"
if (-not $mysql) {
    Write-Host ""
    Write-Host "Sem mysql no PATH, limpe as linhas de teste no Workbench:"
    Write-Host "  DELETE FROM notification_stock_alert_sent WHERE product_id >= 90000;"
}

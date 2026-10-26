# Teste ponta a ponta: monolito (venda) -> RabbitMQ -> notification-service (alerta de estoque).
# Pre-requisitos (cada um em seu terminal, iniciados pelos run-local.ps1 para gerarem os arquivos de log):
#   1) RabbitMQ no ar (docker compose up -d, na pasta back-end)
#   2) notification-service  -> .\run-local.ps1
#   3) monolito (back-end)   -> .\run-local.ps1
# Uso (na pasta notification-service):
#   powershell -ExecutionPolicy Bypass -File .\scripts\test-e2e.ps1
#   powershell -ExecutionPolicy Bypass -File .\scripts\test-e2e.ps1 -Email gerente@gmail.com
# O script cria produtos proprios (nome E2E-<data>-<letra>), entao NAO depende de limpar tabelas
# nem de ter o mysql no PATH. A senha e pedida no terminal (nao e exibida nem gravada).
# Com NOTIFICATION_EMAIL_PROVIDER=gmail, os testes E1 e E4 enviam e-mails reais.

param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Email = "gerente@gmail.com",
    [string]$NotificationLog = "",
    [string]$MonolithLog = "",
    [int]$TimeoutSeconds = 25
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
if (-not $NotificationLog) { $NotificationLog = Join-Path $root "target\e2e\notification-service.log" }
if (-not $MonolithLog) {
    $MonolithLog = Join-Path (Split-Path -Parent $root) "back-end\Intera\adegaunderground\adegaunderground\target\e2e\monolith.log"
}

# ---------------------------------------------------------------- utilitarios
function Log-Length([string]$path) { return (Get-Item $path).Length }

function Read-LogFrom([string]$path, [long]$offset) {
    $fs = [System.IO.File]::Open($path, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, [System.IO.FileShare]::ReadWrite)
    try {
        if ($offset -gt $fs.Length) { $offset = 0 }
        [void]$fs.Seek($offset, [System.IO.SeekOrigin]::Begin)
        $reader = New-Object System.IO.StreamReader($fs, [System.Text.Encoding]::UTF8)
        return $reader.ReadToEnd()
    } finally {
        $fs.Dispose()
    }
}

# Espera ate aparecer uma linha que case com o padrao. Devolve o Match ou $null.
function Wait-LogMatch([string]$path, [long]$offset, [string]$pattern, [int]$timeout) {
    $deadline = (Get-Date).AddSeconds($timeout)
    do {
        $m = [regex]::Match((Read-LogFrom $path $offset), $pattern)
        if ($m.Success) { return $m }
        Start-Sleep -Milliseconds 700
    } while ((Get-Date) -lt $deadline)
    return $null
}

# Espera uma janela fixa e confirma que o padrao NAO apareceu.
function Assert-NoLogMatch([string]$path, [long]$offset, [string]$pattern, [int]$seconds) {
    Start-Sleep -Seconds $seconds
    return -not ([regex]::Match((Read-LogFrom $path $offset), $pattern)).Success
}

function Call-Api([string]$method, [string]$path, $body, [string]$token) {
    $params = @{ Uri = "$BaseUrl$path"; Method = $method; UseBasicParsing = $true }
    if ($token) { $params.Headers = @{ Authorization = "Bearer $token" } }
    if ($null -ne $body) {
        $params.ContentType = "application/json"
        $params.Body = ($body | ConvertTo-Json -Depth 6 -Compress)
    }
    $status = 0; $content = ""
    try {
        $r = Invoke-WebRequest @params
        $status = [int]$r.StatusCode
        $content = $r.Content
    } catch {
        $resp = $_.Exception.Response
        if ($null -eq $resp) { throw "Sem resposta de $BaseUrl$path. O monolito esta no ar? ($($_.Exception.Message))" }
        $status = [int]$resp.StatusCode
        try { $content = (New-Object System.IO.StreamReader($resp.GetResponseStream())).ReadToEnd() } catch { $content = "" }
    }
    $json = $null
    if ($content) { try { $json = $content | ConvertFrom-Json } catch { $json = $null } }
    return [pscustomobject]@{ Status = $status; Json = $json; Raw = $content }
}

$results = @()
function Record([string]$test, [bool]$ok, [string]$detail) {
    $script:results += [pscustomobject]@{ Teste = $test; Resultado = $(if ($ok) { "PASSOU" } else { "FALHOU" }); Detalhe = $detail }
}

# ---------------------------------------------------------------- pre-condicoes
foreach ($f in @(@("notification-service", $NotificationLog), @("monolito", $MonolithLog))) {
    if (-not (Test-Path $f[1])) {
        throw "Log do $($f[0]) nao encontrado em $($f[1]). Pare o servico e inicie de novo pelo run-local.ps1 (ele grava esse arquivo)."
    }
}

$secure = Read-Host "Senha do usuario $Email (nao sera exibida)" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try { $plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }

$login = Call-Api "POST" "/funcionarios/login" @{ email = $Email; senhaCripto = $plain } ""
$plain = $null
if ($login.Status -ne 200 -or -not $login.Json.token) { throw "Login falhou (HTTP $($login.Status)). Confira e-mail e senha." }
$token = $login.Json.token
$funcId = [int]$login.Json.id
Write-Host "Login OK (funcionario id $funcId)."

$stamp = (Get-Date).ToString("yyyyMMddHHmmss")

function New-TestProduct([string]$letter, [int]$qty, [int]$min, [string]$categoria) {
    $body = @{
        nome = "E2E-$stamp-$letter"; preco = 10.00; embalagem = "LATA"; volumeMl = 350
        qtdMinima = $min; qtdUnidade = $qty; categoria = $categoria
    }
    $r = Call-Api "POST" "/produtos" $body $token
    if ($r.Status -ne 201 -or -not $r.Json.idProduto) { throw "Nao consegui criar o produto de teste $letter (HTTP $($r.Status)): $($r.Raw)" }
    return [pscustomobject]@{ Id = [int]$r.Json.idProduto; Name = "E2E-$stamp-$letter" }
}

function Sell($items) {
    $body = @{ idFuncionario = $funcId; formaPagamento = "DINHEIRO"; pago = $true; itens = @($items) }
    return Call-Api "POST" "/eventos/venda" $body $token
}

function Item([int]$productId, [int]$qty) { return @{ idProduto = $productId; quantidade = $qty } }

# ---------------------------------------------------------------- E1: primeiro alerta do dia
Write-Host "`nE1: venda leva o saldo abaixo do minimo (primeiro alerta do dia)..."
$a = New-TestProduct "A" 11 10 "BEBIDA_UNIDADE"
$oM = Log-Length $MonolithLog; $oN = Log-Length $NotificationLog
$r = Sell @(Item $a.Id 2)
$pub = Wait-LogMatch $MonolithLog $oM "stock_alert_published eventId=\S+ productId=$($a.Id)\s" $TimeoutSeconds
$proc = Wait-LogMatch $NotificationLog $oN "stock_alert_processed eventId=\S+ productId=$($a.Id) result=(\w+)" $TimeoutSeconds
$mail = Wait-LogMatch $NotificationLog $oN "email_sent provider=\w+ .*$([regex]::Escape($a.Name))" 5
$okE1 = ($r.Status -eq 201) -and $pub -and $proc -and ($proc.Groups[1].Value -eq "SENT") -and $mail
Record "E1. Primeiro alerta do dia envia e-mail" $okE1 ("venda HTTP $($r.Status); publicado=$([bool]$pub); resultado=$(if ($proc) { $proc.Groups[1].Value } else { 'sem log' }); email=$([bool]$mail)")

# ---------------------------------------------------------------- E2: segundo alerta do mesmo produto no dia
Write-Host "E2: segunda venda do mesmo produto no mesmo dia..."
$oM = Log-Length $MonolithLog; $oN = Log-Length $NotificationLog
$r = Sell @(Item $a.Id 1)
$pub = Wait-LogMatch $MonolithLog $oM "stock_alert_published eventId=\S+ productId=$($a.Id)\s" $TimeoutSeconds
$proc = Wait-LogMatch $NotificationLog $oN "stock_alert_processed eventId=\S+ productId=$($a.Id) result=(\w+)" $TimeoutSeconds
$noMail = Assert-NoLogMatch $NotificationLog $oN "email_sent provider=\w+ .*$([regex]::Escape($a.Name))" 3
$okE2 = ($r.Status -eq 201) -and $pub -and $proc -and ($proc.Groups[1].Value -eq "ALREADY_SENT_TODAY") -and $noMail
Record "E2. Segundo alerta do dia nao reenvia" $okE2 ("venda HTTP $($r.Status); publicado=$([bool]$pub); resultado=$(if ($proc) { $proc.Groups[1].Value } else { 'sem log' }); sem novo email=$noMail")

# ---------------------------------------------------------------- E3: saldo acima do minimo
Write-Host "E3: venda que mantem o saldo acima do minimo..."
$b = New-TestProduct "B" 100 10 "BEBIDA_UNIDADE"
$oM = Log-Length $MonolithLog; $oN = Log-Length $NotificationLog
$r = Sell @(Item $b.Id 1)
$noPub = Assert-NoLogMatch $MonolithLog $oM "stock_alert_published eventId=\S+ productId=$($b.Id)\s" 6
$noProc = Assert-NoLogMatch $NotificationLog $oN "productId=$($b.Id)\s" 1
$okE3 = ($r.Status -eq 201) -and $noPub -and $noProc
Record "E3. Saldo acima do minimo nao gera alerta" $okE3 ("venda HTTP $($r.Status); nada publicado=$noPub; nada consumido=$noProc")

# ---------------------------------------------------------------- E4: estoque negativo (critico)
Write-Host "E4: venda sem estoque suficiente (saldo negativo)..."
$c = New-TestProduct "C" 0 5 "DIVERSOS"
$oM = Log-Length $MonolithLog; $oN = Log-Length $NotificationLog
$r = Sell @(Item $c.Id 1)
$pub = Wait-LogMatch $MonolithLog $oM "stock_alert_published eventId=\S+ productId=$($c.Id)\s" $TimeoutSeconds
$proc = Wait-LogMatch $NotificationLog $oN "stock_alert_processed eventId=\S+ productId=$($c.Id) result=(\w+)" $TimeoutSeconds
$mail = Wait-LogMatch $NotificationLog $oN "email_sent provider=\w+ .*negativo.*$([regex]::Escape($c.Name))" 5
$okE4 = ($r.Status -eq 201) -and $pub -and $proc -and ($proc.Groups[1].Value -eq "SENT") -and $mail
Record "E4. Estoque negativo gera alerta critico" $okE4 ("venda HTTP $($r.Status); publicado=$([bool]$pub); resultado=$(if ($proc) { $proc.Groups[1].Value } else { 'sem log' }); assunto com 'negativo'=$([bool]$mail)")

# ---------------------------------------------------------------- E5: venda com erro nao publica (rollback)
Write-Host "E5: venda que falha no meio (produto inexistente) nao publica alerta..."
$d = New-TestProduct "D" 11 10 "BEBIDA_UNIDADE"
$oM = Log-Length $MonolithLog; $oN = Log-Length $NotificationLog
$r = Sell @((Item $d.Id 2), (Item 99999999 1))
$noPub = Assert-NoLogMatch $MonolithLog $oM "stock_alert_published eventId=\S+ productId=$($d.Id)\s" 6
$noProc = Assert-NoLogMatch $NotificationLog $oN "productId=$($d.Id)\s" 1
$after = Call-Api "GET" "/produtos/$($d.Id)" $null $token
$qtdAfter = if ($after.Json) { [int]$after.Json.qtdUnidade } else { -1 }
$okE5 = ($r.Status -ge 400) -and $noPub -and $noProc -and ($qtdAfter -eq 11)
Record "E5. Venda com erro faz rollback e nao publica" $okE5 ("venda HTTP $($r.Status) (esperado 4xx); nada publicado=$noPub; estoque apos=$qtdAfter (esperado 11)")

# ---------------------------------------------------------------- resultado
Write-Host ""
$results | Format-Table -AutoSize -Wrap
$failed = @($results | Where-Object { $_.Resultado -eq "FALHOU" }).Count
Write-Host "Produtos criados neste teste: E2E-$stamp-A..D (ids $($a.Id), $($b.Id), $($c.Id), $($d.Id))."
Write-Host "Para limpar depois (Workbench):"
Write-Host "  DELETE FROM notification_stock_alert_sent WHERE product_id IN ($($a.Id),$($b.Id),$($c.Id),$($d.Id));"
Write-Host "  DELETE FROM item_evento WHERE id_produto IN ($($a.Id),$($b.Id),$($c.Id),$($d.Id));"
Write-Host "  DELETE FROM tbl_produto WHERE id_produto IN ($($a.Id),$($b.Id),$($c.Id),$($d.Id));"
if ($failed -gt 0) {
    Write-Host "`n$failed teste(s) FALHARAM. Veja os logs:`n  $MonolithLog`n  $NotificationLog"
    exit 1
}
Write-Host "`nTodos os testes passaram."

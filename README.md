# notification-service

Microsservico da Adega Underground que recebe alertas de estoque pelo RabbitMQ e envia e-mail para a Diretoria.

Spring Boot 4.1 · Java 21 · RabbitMQ · MySQL (`adega_underground`) · Gmail SMTP

## Como funciona

1. O back-end publica o evento `stock.below-minimum` no exchange `adega.stock.events` depois do commit da venda.
2. O listener (`adapter/in/messaging`) so desserializa e chama o caso de uso.
3. O caso de uso reserva (produto, dia) na tabela `notification_stock_alert_sent`, renderiza o e-mail e envia.
   Tudo na mesma transacao: se o envio falhar, a reserva e desfeita.
4. So depois disso a mensagem e confirmada (ack) e sai da fila.

Regras: no maximo 1 alerta por produto por dia (dia do calendario em America/Sao_Paulo) e gravidade
`CRITICAL` (saldo < 0), `HIGH` (= 0) ou `MEDIUM` (<= minimo).

### Falhas e retry com atraso

| Situacao | O que acontece |
|---|---|
| Gmail fora do ar (falha temporaria) | A mensagem vai para `notification.stock-alert.wait.30s` (sem consumidor). Apos o TTL de 30 s o RabbitMQ a devolve para a fila principal. Ate 3 novas tentativas. |
| Tentativas esgotadas | Vai para `notification.stock-alert.dlq`. |
| JSON invalido ou campo obrigatorio ausente | Vai direto para a DLQ, sem retry. |
| Mesmo produto no mesmo dia | A segunda mensagem e confirmada sem enviar nada. |

## Pre-requisitos

- Java 21, Docker Desktop
- RabbitMQ rodando (`docker compose up -d` no repositorio `back-end`)
- Tabela `notification_stock_alert_sent` criada (`migrations/001_...` do repositorio `database`)

## Executar

```powershell
Copy-Item .env.example .env      # preencha DB_PASSWORD e RABBITMQ_PASSWORD
powershell -ExecutionPolicy Bypass -File .\run-local.ps1
```

Por padrao o e-mail e **stub** (so aparece no log). Para envio real, defina no `.env`
`NOTIFICATION_EMAIL_PROVIDER=gmail`, `GMAIL_USERNAME` e `GMAIL_APP_PASSWORD` (senha de app, exige verificacao em duas etapas).

## Testes

```powershell
.\mvnw.cmd test
```

## Limitacoes conhecidas

- Se o Gmail aceitar o e-mail e o servico cair antes do commit no banco, a reentrega da mensagem reenvia o alerta.
- Se o back-end publicar enquanto nao existe fila ligada ao exchange (servico nunca iniciado), o RabbitMQ descarta a mensagem.
  O estoque critico tambem aparece no relatorio diario.
- Retry com uma unica fila de espera (30 s). Atrasos crescentes (30 s, 2 min, 10 min) ficam para uma proxima versao.
- Testes de integracao com Testcontainers (concorrencia e fluxo das filas) ficam para uma proxima versao.

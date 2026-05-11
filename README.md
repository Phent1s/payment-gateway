# Payment Gateway

A standalone payment gateway built as a university coursework project. Simulates a real PSP (Payment Service Provider) processing pipeline: merchant initiates a deposit or withdrawal, the gateway routes it to a mock provider, the provider sends a callback, and the final status is delivered back to the merchant. All transaction lifecycle events are recorded in Redis for audit.

---

## Table of Contents

- [Tech Stack](#tech-stack)
- [Architecture Overview](#architecture-overview)
- [Prerequisites](#prerequisites)
- [Quick Start](#quick-start)
- [Configuration](#configuration)
- [Database Migrations](#database-migrations)
- [Domain Model](#domain-model)
- [API Reference](#api-reference)
  - [Authentication](#authentication)
  - [Deposits](#deposits)
  - [Withdrawals](#withdrawals)
  - [Transactions](#transactions)
  - [Provider Simulator](#provider-simulator)
  - [Audit & Debug](#audit--debug)
  - [Reference Data](#reference-data)
  - [Health](#health)
- [Payment Methods](#payment-methods)
- [Callback Modes](#callback-modes)
- [Mock Payment Cases](#mock-payment-cases)
- [Audit Trail](#audit-trail)
- [Reconciliation](#reconciliation)
- [Web UI](#web-ui)
- [Running Tests](#running-tests)
- [Project Structure](#project-structure)

---

## Tech Stack

| Layer            | Technology                          |
|------------------|-------------------------------------|
| Language         | Java 23                             |
| Framework        | Spring Boot 3.4.5                   |
| Build            | Maven (Maven Wrapper included)      |
| Database         | PostgreSQL 16                       |
| Migrations       | Liquibase                           |
| Cache / Audit    | Redis 7                             |
| Security         | Spring Security (API Key filter)    |
| Async processing | `CompletableFuture` + named Executor|
| Infrastructure   | Docker + Docker Compose             |
| Frontend         | HTML5, Bootstrap 5.3, Vanilla JS    |
| Testing          | JUnit 5, Spring Boot Test, H2       |

---

## Architecture Overview

```
Merchant (UI / API client)
        │
        │  POST /api/v1/deposits
        │  POST /api/v1/withdrawals
        ▼
┌─────────────────────────────────┐
│         Payment Gateway         │
│                                 │
│  TransactionController          │
│       │                         │
│  TransactionService             │
│       │  saves to PostgreSQL    │
│       │  logs to Redis          │
│       │                         │
│  MockProviderService ◄──────────┤
│       │  async callback         │
│       │  (AUTO / MOCK_CASE)     │
│       ▼                         │
│  POST /api/v1/callback          │
│  (public, called by provider)   │
│       │                         │
│  ReconciliationService          │
│  (@Scheduled — closes stuck     │
│   PROCESSING txns after 3 min)  │
└─────────────────────────────────┘
        │
        ▼
 PostgreSQL (transactions, banks,
            payment_method_configurations)
 Redis     (audit:transaction:{uuid})
```

**Callback flow:**

1. Merchant calls `POST /deposits` or `POST /withdrawals`.
2. Gateway creates a transaction with status `PROCESSING`, forwards the request to `MockProviderService`.
3. Depending on `callbackMode` of the selected payment method:
   - **AUTO** — mock provider schedules an async callback (2–8 s delay, 80 % success rate).
   - **MANUAL** — provider holds the request; the operator approves/declines via Provider Simulator.
   - **MOCK_CASE** — the result is determined instantly by the chosen `MockPaymentCase` scenario.
4. Provider sends `POST /api/v1/callback` with final status.
5. Gateway updates transaction status, notifies merchant's `merchantCallbackUrl` (if provided), writes audit event to Redis.

---

## Prerequisites

- **Docker Desktop** (or Docker Engine + Compose v2)
- **Java 23** (`java -version`)
- **Maven** (or use the included `./mvnw`)

---

## Quick Start

```bash
# 1. Start PostgreSQL 16 and Redis 7
docker compose up -d

# 2. Wait for containers to be healthy, then start the app
./mvnw spring-boot:run

# 3. Open the web UI
open http://localhost:8080
```

The first startup runs all Liquibase migrations automatically and seeds banks and payment methods.

To stop everything:

```bash
# Stop the app with Ctrl+C, then:
docker compose down
```

To wipe all data and start fresh:

```bash
docker compose down -v
```

---

## Configuration

All settings are in `src/main/resources/application.yaml`.

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | HTTP port |
| `gateway.api-key` | `test-api-key-12345` | API key for protected endpoints |
| `gateway.callback-base-url` | `http://localhost:8080` | Base URL used to build the callback URL sent to the mock provider |
| `gateway.mock.success-rate` | `80` | Success probability (%) for AUTO-mode callbacks |
| `gateway.mock.min-delay-seconds` | `2` | Minimum callback delay for AUTO mode |
| `gateway.mock.max-delay-seconds` | `8` | Maximum callback delay for AUTO mode |
| `gateway.reconciliation.timeout-minutes` | `3` | Minutes before a stuck PROCESSING transaction is closed |
| `gateway.reconciliation.check-interval-ms` | `30000` | How often the reconciliation job runs (ms) |

**Database connection** (matches `docker-compose.yml`):

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/payment_gateway
    username: pguser
    password: pgpassword
```

---

## Database Migrations

Migrations are managed by Liquibase and run automatically on startup.

| Changeset | File | Description |
|---|---|---|
| `001` | `001-init.sql` | `transactions` table with all columns and indexes |
| `002` | `002-banks.sql` | `banks` table + seed data for 6 Ukrainian banks |
| `003` | `003-payment-method-configurations.sql` | `payment_method_configurations` table + 7 method configs |
| `004` | `004-transaction-new-columns.sql` | Adds `payment_method_code`, `operation_type` to transactions |

---

## Domain Model

### Transaction statuses

| Status | Description |
|---|---|
| `PENDING` | Created, not yet sent to provider |
| `PROCESSING` | Sent to provider, awaiting callback |
| `SUCCESS` | Provider confirmed successful processing |
| `FAILED` | Provider returned an error or reconciliation timed out |

### Transaction types

| Type | Description |
|---|---|
| `DEPOSIT` | Incoming payment to merchant account |
| `WITHDRAWAL` | Outgoing payout from merchant account |

### Operation types (audit)

| OperationType | Meaning |
|---|---|
| `DEPOSIT_INIT` | Deposit was initiated |
| `DEPOSIT_CALLBACK` | Callback received for a deposit |
| `WITHDRAWAL_INIT` | Withdrawal was initiated |
| `WITHDRAWAL_CALLBACK` | Callback received for a withdrawal |

---

## API Reference

### Authentication

All endpoints except the ones listed below require the `X-Api-Key` header:

```
X-Api-Key: test-api-key-12345
```

**Public endpoints (no key needed):**
- `POST /api/v1/callback`
- `GET /api/v1/banks`
- `GET /api/v1/payment-methods`
- `GET /api/v1/payment-methods/mock-cases`
- `GET /actuator/health`
- `GET /` (web UI)

Missing or invalid key returns `401 Unauthorized`.

---

### Deposits

#### `POST /api/v1/deposits`

Creates a new deposit transaction.

**Headers:** `Content-Type: application/json`, `X-Api-Key: {key}`

**Request body:**

```json
{
  "merchantId":        "MERCHANT_001",
  "externalId":        "order_abc123",
  "amount":            1500.00,
  "currency":          "UAH",
  "paymentMethodCode": "privatbank_card",
  "cardNumber":        "4111111111111111",
  "cardExpiry":        "12/27",
  "cardCvv":           "123",
  "cardholderName":    "IVAN PETRENKO",
  "bankCode":          "privatbank",
  "testCase":          "SUCCESS",
  "merchantCallbackUrl": "https://example.com/webhook"
}
```

| Field | Required | Description |
|---|---|---|
| `merchantId` | Yes | Merchant identifier |
| `externalId` | Yes | Merchant-side order ID (unique per merchant) |
| `amount` | Yes | Amount > 0, up to 4 decimal places |
| `currency` | Yes | Always `"UAH"` |
| `paymentMethodCode` | No* | Payment method config code (preferred) |
| `paymentMethod` | No* | Fallback enum: `CARD` / `BANK_TRANSFER` |
| `cardNumber` | No | 16-digit card number (CARD methods) |
| `cardExpiry` | No | Card expiry in `MM/YY` format |
| `cardCvv` | No | 3–4 digit CVV |
| `cardholderName` | No | Cardholder full name in Latin uppercase |
| `bankCode` | No | Bank code from `/api/v1/banks` |
| `testCase` | No | `MockPaymentCase` value (only for `mock_scenario` method) |
| `merchantCallbackUrl` | No | URL to receive final status POST |

\* At least one of `paymentMethodCode` or `paymentMethod` should be provided.

**Response `202 Accepted`:**

```json
{
  "id":                    "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "merchantId":            "MERCHANT_001",
  "externalId":            "order_abc123",
  "type":                  "DEPOSIT",
  "status":                "PROCESSING",
  "amount":                1500.00,
  "currency":              "UAH",
  "paymentMethodCode":     "privatbank_card",
  "cardMask":              "**** **** **** 1111",
  "providerTransactionId": "prov_a1b2c3",
  "createdAt":             "2026-05-08T14:30:00",
  "updatedAt":             "2026-05-08T14:30:00"
}
```

**Errors:**

| Code | Reason |
|---|---|
| `400` | Validation failed (missing fields, amount ≤ 0) |
| `400` | Duplicate `externalId` for this `merchantId` |
| `401` | Missing or invalid API key |

---

### Withdrawals

#### `POST /api/v1/withdrawals`

Creates a withdrawal (payout) transaction. Request and response structure mirrors deposits.
Card expiry and CVV are not required for withdrawals.

```json
{
  "merchantId":        "MERCHANT_001",
  "externalId":        "payout_xyz789",
  "amount":            750.00,
  "currency":          "UAH",
  "paymentMethodCode": "privatbank_card",
  "cardNumber":        "4111111111111111",
  "cardholderName":    "IVAN PETRENKO",
  "bankCode":          "privatbank"
}
```

**Response:** `202 Accepted` — same structure as deposit response with `type: "WITHDRAWAL"`.

---

### Transactions

#### `GET /api/v1/transactions/{id}`

Returns a single transaction by UUID.

```
GET /api/v1/transactions/3fa85f64-5717-4562-b3fc-2c963f66afa6
X-Api-Key: test-api-key-12345
```

Response: `200 OK` with transaction object, or `404` if not found.

---

#### `GET /api/v1/transactions`

Returns a paginated list of transactions with optional filters.

**Query parameters:**

| Parameter | Type | Description |
|---|---|---|
| `merchantId` | string | Filter by merchant (required in most cases) |
| `status` | string | `PENDING` / `PROCESSING` / `SUCCESS` / `FAILED` |
| `type` | string | `DEPOSIT` / `WITHDRAWAL` |
| `page` | int | Page number, 0-based (default: 0) |
| `size` | int | Page size (default: 20) |

**Example:**

```
GET /api/v1/transactions?merchantId=MERCHANT_001&status=SUCCESS&page=0&size=10
```

**Response `200 OK`** — Spring `Page` envelope:

```json
{
  "content": [ /* array of transaction objects */ ],
  "totalElements": 42,
  "totalPages": 5,
  "number": 0,
  "size": 10,
  "first": true,
  "last": false
}
```

---

### Provider Simulator

Simulates actions a payment provider's back-office would perform. Useful for manual testing of MANUAL-mode transactions.

#### `GET /api/v1/provider/transactions`

Returns all transactions, sorted by `createdAt` descending.

| Parameter | Description |
|---|---|
| `status` | Optional status filter |
| `page` | Page number (default: 0) |
| `size` | Page size (default: 20) |

---

#### `POST /api/v1/provider/transactions/{id}/approve`

Approves a MANUAL transaction — sends a `SUCCESS` callback.

```
POST /api/v1/provider/transactions/3fa85f64-5717-4562-b3fc-2c963f66afa6/approve
X-Api-Key: test-api-key-12345
```

Returns `200 OK`. Returns `400` if the transaction is not MANUAL mode or not in `PROCESSING` status.

---

#### `POST /api/v1/provider/transactions/{id}/decline`

Declines a MANUAL transaction — sends a `FAILED` callback with the given error code.

```json
{ "errorCode": "INSUFFICIENT_FUNDS" }
```

Valid `errorCode` values: `INSUFFICIENT_FUNDS`, `CARD_BLOCKED`, `LIMIT_EXCEEDED`, `DECLINED_BY_BANK`, `INVALID_CARD`.

Returns `200 OK`.

---

### Audit & Debug

#### `GET /api/v1/mock/audit/{transactionId}`

Returns all audit events for a transaction stored in Redis as a JSON array of raw event strings.

```
GET /api/v1/mock/audit/3fa85f64-5717-4562-b3fc-2c963f66afa6
```

**Response `200 OK`:**

```json
[
  "{\"action\":\"CREATED\",\"operation_type\":\"DEPOSIT_INIT\",\"timestamp\":\"2026-05-08T14:30:00\",\"merchant_id\":\"MERCHANT_001\",\"external_id\":\"order_abc123\"}",
  "{\"action\":\"STATUS_CHANGED\",\"operation_type\":\"DEPOSIT_CALLBACK\",\"timestamp\":\"2026-05-08T14:30:05\",\"old_status\":\"PROCESSING\",\"new_status\":\"SUCCESS\",\"provider_transaction_id\":\"prov_a1b2c3\"}",
  "{\"action\":\"MERCHANT_NOTIFIED\",\"timestamp\":\"2026-05-08T14:30:05\",\"callback_url\":\"https://example.com/webhook\",\"success\":true}"
]
```

---

#### `GET /api/v1/mock/pending/auto`

Returns transactions currently held in the mock provider's in-memory AUTO queue (between PROCESSING and the async callback firing).

---

#### `GET /api/v1/mock/pending/manual`

Returns transactions held in the mock provider's MANUAL queue, waiting for an operator decision.

---

#### `POST /api/v1/callback`

Public endpoint. Called by the mock provider after processing. Can be used to manually send a callback for any PROCESSING transaction.

```json
{
  "gatewayTransactionId":  "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "providerTransactionId": "prov_manual_001",
  "status":                "SUCCESS",
  "amount":                1500.00,
  "currency":              "UAH"
}
```

For a failed callback, add:

```json
{
  "errorCode":    "CARD_BLOCKED",
  "errorMessage": "Card is blocked by issuing bank"
}
```

---

### Reference Data

#### `GET /api/v1/banks`

Returns all active banks. Public, no auth required.

```json
[
  { "code": "privatbank", "name": "ПриватБанк",    "active": true },
  { "code": "monobank",   "name": "Монобанк",       "active": true },
  { "code": "oschadbank", "name": "Ощадбанк",       "active": true },
  { "code": "ukrsibbank", "name": "УкрСибБанк",     "active": true },
  { "code": "raiffeisen", "name": "Райффайзен Банк","active": true },
  { "code": "pumb",       "name": "ПУМБ",           "active": true }
]
```

---

#### `GET /api/v1/payment-methods`

Returns all active `PaymentMethodConfiguration` entries. Public, no auth required.

```json
[
  {
    "code":              "privatbank_card",
    "displayName":       "ПриватБанк — Картка",
    "paymentMethodType": "CARD",
    "callbackMode":      "AUTO",
    "supportedBankCode": "privatbank",
    "minAmount":         10,
    "maxAmount":         100000
  }
]
```

---

#### `GET /api/v1/payment-methods/mock-cases`

Returns all `MockPaymentCase` values. Public, no auth required.

```json
[
  { "name": "SUCCESS",            "label": "Успішна операція",         "timeout": false },
  { "name": "INSUFFICIENT_FUNDS", "label": "Недостатньо коштів",       "timeout": false },
  { "name": "CARD_BLOCKED",       "label": "Картку заблоковано",       "timeout": false },
  { "name": "LIMIT_EXCEEDED",     "label": "Перевищено ліміт операцій","timeout": false },
  { "name": "DECLINED_BY_BANK",   "label": "Відхилено банком",         "timeout": false },
  { "name": "INVALID_CARD",       "label": "Невірні дані картки",      "timeout": false },
  { "name": "PROCESSING_TIMEOUT", "label": "Таймаут обробки (демо реконсиляції)", "timeout": true }
]
```

---

### Health

#### `GET /actuator/health`

Returns application health including DB and Redis status. No auth required.

```json
{
  "status": "UP",
  "components": {
    "db":    { "status": "UP" },
    "redis": { "status": "UP" }
  }
}
```

---

## Payment Methods

Configured in the `payment_method_configurations` table (seeded by migration `003`):

| Code | Display Name | Type | Callback Mode | Bank | Min (UAH) | Max (UAH) |
|---|---|---|---|---|---|---|
| `privatbank_card` | ПриватБанк — Картка | CARD | AUTO | privatbank | 10 | 100 000 |
| `monobank_card` | Monobank — Картка | CARD | AUTO | monobank | 10 | 100 000 |
| `oschadbank_card` | Ощадбанк — Картка | CARD | AUTO | oschadbank | 10 | 50 000 |
| `ukrsibbank_card` | УкрСибБанк — Картка | CARD | AUTO | ukrsibbank | 10 | 50 000 |
| `bank_transfer` | Банківський переказ (IBAN) | BANK_TRANSFER | AUTO | — | 100 | 500 000 |
| `manual_test` | Ручне тестування | CARD | MANUAL | — | 1 | 1 000 000 |
| `mock_scenario` | Тестові сценарії (MockCase) | CARD | MOCK_CASE | — | 1 | 1 000 000 |

---

## Callback Modes

Each payment method has a `callbackMode` that controls how the mock provider processes the transaction:

### AUTO
The mock provider schedules an asynchronous callback with a random delay (`min-delay-seconds`–`max-delay-seconds`). The outcome is determined by `success-rate` (80 % success by default). This simulates real async provider behavior.

### MANUAL
No callback is scheduled. The transaction stays in `PROCESSING` until an operator explicitly approves or declines it via the Provider Simulator endpoints or the Provider tab in the web UI. Useful for testing manual review flows.

### MOCK_CASE
The outcome is determined immediately by the `testCase` field in the request. The callback is sent asynchronously but with zero delay. This allows deterministic testing of all error scenarios without waiting.

---

## Mock Payment Cases

Available values for the `testCase` field (only used with `paymentMethodCode: "mock_scenario"`):

| Case | Result | Error Code | Description |
|---|---|---|---|
| `SUCCESS` | SUCCESS | — | Transaction completes successfully |
| `INSUFFICIENT_FUNDS` | FAILED | `INSUFFICIENT_FUNDS` | Insufficient funds on the account |
| `CARD_BLOCKED` | FAILED | `CARD_BLOCKED` | Card blocked by issuing bank |
| `LIMIT_EXCEEDED` | FAILED | `LIMIT_EXCEEDED` | Card transaction limit exceeded |
| `DECLINED_BY_BANK` | FAILED | `DECLINED_BY_BANK` | Transaction declined by issuing bank |
| `INVALID_CARD` | FAILED | `INVALID_CARD` | Invalid card credentials provided |
| `PROCESSING_TIMEOUT` | FAILED* | `RECONCILIATION_TIMEOUT` | No callback ever sent — reconciliation closes the transaction after the configured timeout |

\* Closed by `ReconciliationService`, not by a provider callback.

---

## Audit Trail

Every transaction lifecycle event is appended to a Redis list:

```
Key: audit:transaction:{uuid}
Type: List (RPUSH)
```

Each entry is a JSON string. Event types:

| Action | Triggered by | Key Fields |
|---|---|---|
| `CREATED` | Deposit/withdrawal init | `merchant_id`, `external_id`, `operation_type` |
| `STATUS_CHANGED` | Callback received | `old_status`, `new_status`, `provider_transaction_id`, `operation_type` |
| `CALLBACK_RECEIVED` | `POST /api/v1/callback` | `provider_transaction_id`, `status` |
| `MERCHANT_NOTIFIED` | Outgoing webhook to merchant | `callback_url`, `success` |
| `RECONCILED` | Reconciliation job | `reason`, `timeout_minutes` |

The Audit tab in the web UI reads these events and renders them as a visual timeline.

---

## Reconciliation

`ReconciliationService` runs as a `@Scheduled` task:

- **Check interval:** every 30 seconds (`gateway.reconciliation.check-interval-ms`)
- **Condition:** transactions in `PROCESSING` status with `updatedAt` older than 3 minutes (`gateway.reconciliation.timeout-minutes`)
- **Action:** sets status to `FAILED`, sets `errorCode = "RECONCILIATION_TIMEOUT"`, writes a `RECONCILED` audit event to Redis

This handles cases where the provider never sends a callback (network issues, `PROCESSING_TIMEOUT` mock case).

To demo reconciliation: create a deposit with `paymentMethodCode: "mock_scenario"` and `testCase: "PROCESSING_TIMEOUT"`, then wait ~3 minutes.

---

## Web UI

Available at `http://localhost:8080` after starting the app.

### Tab 1 — Merchant (Мерчант)

- Deposit / Withdrawal toggle
- Form: Merchant ID, External ID, Amount (UAH), Payment Method, Bank, Card details (shown for CARD methods)
- MockPaymentCase selector (shown only when `mock_scenario` method is selected)
- Amount hint: min/max limits from the selected payment method configuration
- Inline field validation: Merchant ID format, External ID format, amount min/max, card number (16 digits), card expiry (MM/YY, not expired), CVV (3–4 digits), cardholder name (Latin uppercase)
- Result card: shows transaction ID, status, amount; auto-polls status every 2 s while PROCESSING
- Recent transactions table for the current merchant

### Tab 2 — Provider (Провайдер)

- Auto-refreshes every 3 seconds
- **Manual pending** section: shows all PROCESSING transactions with `paymentMethodCode = manual_test`; Approve / Decline buttons; Decline opens a modal to select the error code
- **All transactions** table with status filter and pagination

### Tab 3 — Audit (Аудит)

- UUID input to search a transaction
- Transaction info card (status, type, amount, merchant, timestamps, error)
- Redis event timeline with color-coded dots per event type

---

## Running Tests

```bash
./mvnw test
```

Tests use an in-memory H2 database and a mock/embedded Redis. Liquibase is disabled for tests; the schema is created by Hibernate `create-drop`.

Test configuration: `src/test/resources/application.yaml`

---

## Project Structure

```
payment-gateway/
├── docker-compose.yml
├── pom.xml
├── postman/
│   └── Payment_Gateway.postman_collection.json
└── src/
    ├── main/
    │   ├── java/com/coursework/paymentgateway/
    │   │   ├── PaymentGatewayApplication.java
    │   │   ├── config/
    │   │   │   ├── AppConfig.java            # Executor beans, RestTemplate
    │   │   │   ├── AsyncConfig.java           # Async thread pool configuration
    │   │   │   └── SecurityConfig.java        # API key filter, public path config
    │   │   ├── controller/
    │   │   │   ├── TransactionController.java # POST /deposits, POST /withdrawals, GET /transactions
    │   │   │   ├── CallbackController.java    # POST /callback (public)
    │   │   │   ├── ProviderSimulatorController.java  # /provider/transactions
    │   │   │   ├── MockProviderController.java       # /mock/audit, /mock/pending
    │   │   │   ├── PaymentMethodController.java      # /payment-methods
    │   │   │   ├── BankController.java               # /banks
    │   │   │   └── GlobalExceptionHandler.java
    │   │   ├── domain/
    │   │   │   ├── Transaction.java
    │   │   │   ├── Bank.java
    │   │   │   ├── PaymentMethodConfiguration.java
    │   │   │   ├── TransactionStatus.java     # PENDING, PROCESSING, SUCCESS, FAILED
    │   │   │   ├── TransactionType.java       # DEPOSIT, WITHDRAWAL
    │   │   │   ├── PaymentMethod.java         # CARD, BANK_TRANSFER
    │   │   │   ├── CallbackMode.java          # AUTO, MANUAL, MOCK_CASE
    │   │   │   ├── OperationType.java         # DEPOSIT_INIT/CALLBACK, WITHDRAWAL_INIT/CALLBACK
    │   │   │   └── MockPaymentCase.java       # 7 test scenarios
    │   │   ├── dto/
    │   │   │   ├── DepositRequest.java
    │   │   │   ├── WithdrawalRequest.java
    │   │   │   ├── CallbackRequest.java
    │   │   │   ├── DeclineRequest.java
    │   │   │   ├── TransactionResponse.java
    │   │   │   ├── PaymentMethodConfigDto.java
    │   │   │   ├── BankDto.java
    │   │   │   ├── MockPaymentCaseDto.java
    │   │   │   ├── MerchantCallbackPayload.java
    │   │   │   └── ErrorResponse.java
    │   │   ├── provider/
    │   │   │   ├── MockProviderService.java   # In-memory mock PSP (AUTO/MANUAL/MOCK_CASE)
    │   │   │   └── ProviderRequest.java
    │   │   ├── repository/
    │   │   │   ├── TransactionRepository.java
    │   │   │   ├── BankRepository.java
    │   │   │   └── PaymentMethodConfigRepository.java
    │   │   └── service/
    │   │       ├── TransactionService.java    # Core business logic
    │   │       ├── AuditService.java          # Redis event logging
    │   │       ├── ReconciliationService.java # @Scheduled — closes stuck transactions
    │   │       ├── ProviderSimulatorService.java  # Approve/Decline for MANUAL mode
    │   │       ├── PaymentMethodConfigService.java
    │   │       └── BankService.java
    │   └── resources/
    │       ├── application.yaml
    │       ├── db/changelog/
    │       │   ├── db.changelog-master.xml
    │       │   └── migrations/
    │       │       ├── 001-init.sql
    │       │       ├── 002-banks.sql
    │       │       ├── 003-payment-method-configurations.sql
    │       │       └── 004-transaction-new-columns.sql
    │       └── static/
    │           ├── index.html
    │           ├── css/style.css
    │           └── js/app.js
    └── test/
        ├── java/...
        └── resources/application.yaml        # H2 in-memory, Liquibase disabled
```

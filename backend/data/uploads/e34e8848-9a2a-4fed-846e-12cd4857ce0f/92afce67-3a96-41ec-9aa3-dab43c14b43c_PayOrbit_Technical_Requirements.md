# PayOrbit — Technical Requirements Document

**Version:** 1.0  
**Classification:** Confidential — Engineering Use  
**Status:** Approved for Implementation  
**Stack:** Java 21 / Spring Boot 3.3 · React 18 · PostgreSQL 16 · Redis 7 · Stripe SDK

---

## Table of Contents

1. [API Endpoint Inventory](#1-api-endpoint-inventory)
2. [Authentication and Authorization Model](#2-authentication-and-authorization-model)
3. [Database Schema — Entity List with Fields and Relationships](#3-database-schema)
4. [Stripe Integration Details](#4-stripe-integration-details)
5. [Email System Requirements](#5-email-system-requirements)
6. [Recurring Billing Engine Requirements](#6-recurring-billing-engine-requirements)
7. [Caching Strategy](#7-caching-strategy)
8. [Security Requirements](#8-security-requirements)
9. [Error Handling Patterns](#9-error-handling-patterns)
10. [Rate Limiting Requirements](#10-rate-limiting-requirements)

---

## 1. API Endpoint Inventory

All endpoints are prefixed with `/api/v1`. All requests and responses use `Content-Type: application/json` unless otherwise noted. Authentication is via Bearer JWT in the `Authorization` header except where marked **[PUBLIC]**.

### 1.1 Authentication

| Method | Path | Description | Auth |
|--------|------|-------------|------|
| `POST` | `/auth/register` | Create new tenant + OWNER user. Initiates Stripe Connect onboarding. | PUBLIC |
| `POST` | `/auth/login` | Email + password login. Returns access_token (body) + refresh_token (HttpOnly cookie). | PUBLIC |
| `POST` | `/auth/refresh` | Exchange refresh token cookie for new access token. | PUBLIC (cookie) |
| `POST` | `/auth/logout` | Revoke refresh token, clear cookie. | AUTHENTICATED |
| `POST` | `/auth/forgot-password` | Send password reset email. Always returns 200 to prevent email enumeration. | PUBLIC |
| `POST` | `/auth/reset-password` | Submit new password with reset token. Token must be unused and within 30-minute window. | PUBLIC |
| `POST` | `/auth/accept-invite` | Accept invitation, set password. Token must be within 7-day window. | PUBLIC |

**Request body — POST /auth/register:**
```json
{
  "businessName": "Acme Corp",
  "ownerEmail": "alice@acme.com",
  "ownerFullName": "Alice Smith",
  "password": "S3cure!Pass#99",
  "timezone": "America/New_York",
  "currency": "USD"
}
```

**Response — POST /auth/login (200 OK):**
```json
{
  "accessToken": "eyJhbGci...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "usr_01HXYZ",
    "email": "alice@acme.com",
    "fullName": "Alice Smith",
    "role": "OWNER",
    "tenantId": "ten_01HABC"
  }
}
```

---

### 1.2 Tenant & Settings

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/tenant` | Get current tenant profile. | VIEWER |
| `PUT` | `/tenant` | Update tenant settings (name, address, branding, defaults). | OWNER |
| `GET` | `/tenant/stripe-onboarding-url` | Get fresh Stripe Connect onboarding / dashboard URL. | OWNER |
| `GET` | `/tenant/tax-rates` | List all saved tax rates for tenant. | ACCOUNTANT |
| `POST` | `/tenant/tax-rates` | Create a new tax rate. | ACCOUNTANT |
| `PUT` | `/tenant/tax-rates/{id}` | Update a tax rate. Cannot update if used on a SENT+ invoice. | ACCOUNTANT |
| `DELETE` | `/tenant/tax-rates/{id}` | Soft-delete a tax rate. Blocked if in use on active invoices. | ACCOUNTANT |
| `PUT` | `/tenant/logo` | Upload tenant logo. `multipart/form-data`. Max 2MB. JPEG/PNG only. | ADMIN |

**Business rules — PUT /tenant:**
- `defaultCurrency` changes affect only future invoices; existing invoices retain their currency.
- `invoiceNumberPrefix` changes affect the next generated invoice number.
- If `defaultPaymentTermsDays` is changed, existing DRAFT invoices are NOT updated automatically.

---

### 1.3 Users

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/users` | List all users in tenant (paginated). | ADMIN |
| `POST` | `/users/invite` | Invite a new user by email with a specified role. | ADMIN |
| `GET` | `/users/{id}` | Get user detail. Users can always fetch their own record. | ADMIN |
| `PUT` | `/users/{id}/role` | Update user role. OWNER cannot change own role. | OWNER |
| `PUT` | `/users/{id}/deactivate` | Deactivate a user. Cannot deactivate the sole OWNER. | OWNER |
| `PUT` | `/users/me/profile` | Update own display name and password. | AUTHENTICATED |

---

### 1.4 Clients

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/clients` | List clients. Supports `?search=`, `?status=ACTIVE\|ARCHIVED`, `?page=`, `?size=`. | VIEWER |
| `POST` | `/clients` | Create new client. | ACCOUNTANT |
| `GET` | `/clients/{id}` | Get client detail including invoice summary stats. | VIEWER |
| `PUT` | `/clients/{id}` | Update client. | ACCOUNTANT |
| `PUT` | `/clients/{id}/archive` | Soft-archive client. Blocked if client has SENT/OVERDUE invoices. | ADMIN |
| `DELETE` | `/clients/{id}` | Hard-delete. Only allowed if client has zero invoices. | ADMIN |
| `GET` | `/clients/{id}/invoices` | Paginated list of invoices for this client. | VIEWER |
| `GET` | `/clients/{id}/statement` | Generate client statement (date range required). Returns JSON or triggers PDF download via `?format=pdf`. | ACCOUNTANT |

---

### 1.5 Invoices

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/invoices` | List invoices. Supports filtering by `status`, `clientId`, `dateFrom`, `dateTo`, `currency`, `?page`, `?size`, `?sort`. | VIEWER |
| `POST` | `/invoices` | Create invoice (status=DRAFT). | ACCOUNTANT |
| `GET` | `/invoices/{id}` | Get invoice with full line items, payment records, and status history. | VIEWER |
| `PUT` | `/invoices/{id}` | Update invoice. Only allowed when status=DRAFT. | ACCOUNTANT |
| `POST` | `/invoices/{id}/send` | Transition DRAFT → SENT. Sends email. Validates all required fields first. | ACCOUNTANT |
| `POST` | `/invoices/{id}/void` | Void invoice. Requires `voidReason` in body. Blocked on PAID invoices. | ACCOUNTANT |
| `POST` | `/invoices/{id}/duplicate` | Create a new DRAFT invoice from an existing invoice's data. | ACCOUNTANT |
| `POST` | `/invoices/{id}/record-payment` | Manually record a payment (e.g., bank transfer). Body: `{amount, currency, paymentMethodType, paidAt, notes}`. | ACCOUNTANT |
| `POST` | `/invoices/{id}/refund` | Initiate full Stripe refund. Calls Stripe Refund API. | ADMIN |
| `GET` | `/invoices/{id}/pdf` | Download PDF invoice. Returns `application/pdf`. Generates if not cached. | VIEWER |
| `GET` | `/invoices/{id}/payment-link` | Get or regenerate public payment URL for this invoice. | ACCOUNTANT |

**Request body — POST /invoices:**
```json
{
  "clientId": "cli_01HXYZ",
  "invoiceNumber": "INV-0042",
  "issueDate": "2025-01-15",
  "dueDate": "2025-02-14",
  "currency": "USD",
  "lineItems": [
    {
      "description": "Web Development — January",
      "quantity": 40,
      "unitPrice": 150.00,
      "unit": "hrs",
      "taxRateId": "tax_01HGST"
    }
  ],
  "discountType": "PERCENTAGE",
  "discountValue": 10,
  "notes": "Thank you for your business.",
  "internalNotes": "Checked against SOW-2025-001"
}
```

**Validation rules — POST/PUT /invoices:**
- `issueDate` must be ≤ today.
- `dueDate` must be ≥ `issueDate`.
- At least 1 line item required on send (not required on save-as-draft).
- `quantity` must be > 0 and ≤ 999999.999999.
- `unitPrice` must be ≥ 0 (credit lines via negative unit price, not negative quantity).
- `discountValue` when `PERCENTAGE`: must be 0–100 inclusive.
- `discountValue` when `FLAT`: must be ≥ 0 and ≤ computed subtotal.
- `invoiceNumber` must be unique within the tenant (case-insensitive).
- `currency` must be a valid ISO 4217 code from the allowed list.

---

### 1.6 Public Payment Endpoints (Unauthenticated)

| Method | Path | Description | Auth |
|--------|------|-------------|------|
| `GET` | `/pay/{invoiceToken}` | Get public invoice view data (no sensitive business data). Returns invoice summary for payment page. Marks invoice as VIEWED if previously SENT. | PUBLIC |
| `POST` | `/pay/{invoiceToken}/checkout-session` | Create Stripe Checkout Session for this invoice. Returns `{sessionUrl}`. | PUBLIC |
| `GET` | `/pay/{invoiceToken}/pdf` | Download PDF invoice (public, token-gated). | PUBLIC |

**`invoiceToken`** is a signed JWT containing `{invoice_id, tenant_id}` with 90-day expiry, signed with the tenant's payment link secret.

**Business rules — GET /pay/{invoiceToken}:**
- If invoice status is VOID, return 410 Gone with `{"error": "INVOICE_VOIDED"}`.
- If invoice status is PAID, return invoice data with `{"isPaid": true}` and disable payment button.
- If token is expired, return 410 Gone with `{"error": "LINK_EXPIRED"}`.

---

### 1.7 Payments

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/payments` | List payment records for tenant. Filterable by `invoiceId`, `dateFrom`, `dateTo`. | ACCOUNTANT |
| `GET` | `/payments/{id}` | Get individual payment record. | ACCOUNTANT |

---

### 1.8 Recurring Schedules

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/recurring-schedules` | List schedules. Filter by `status`, `clientId`. | ACCOUNTANT |
| `POST` | `/recurring-schedules` | Create new schedule. | ACCOUNTANT |
| `GET` | `/recurring-schedules/{id}` | Get schedule detail including generated invoices. | ACCOUNTANT |
| `PUT` | `/recurring-schedules/{id}` | Update schedule (only allowed if status=ACTIVE and no invoices generated yet, or if changing future-only fields). | ADMIN |
| `POST` | `/recurring-schedules/{id}/pause` | Pause an ACTIVE schedule. Next invoice will not generate until resumed. | ADMIN |
| `POST` | `/recurring-schedules/{id}/resume` | Resume a PAUSED schedule. Recalculates `nextRunDate` from today. | ADMIN |
| `DELETE` | `/recurring-schedules/{id}` | Cancel and delete a schedule. Cannot delete if it has generated invoices; use pause instead. | ADMIN |

**Request body — POST /recurring-schedules:**
```json
{
  "clientId": "cli_01HXYZ",
  "cycleType": "MONTHLY",
  "startDate": "2025-02-01",
  "endDate": null,
  "autoSend": true,
  "autoCharge": false,
  "templateInvoice": {
    "currency": "USD",
    "lineItems": [...],
    "discountType": null,
    "notes": "Monthly retainer — {{MONTH}} {{YEAR}}"
  }
}
```

**Template variables:** `{{MONTH}}`, `{{YEAR}}`, `{{INVOICE_NUMBER}}`, `{{DUE_DATE}}` are interpolated at generation time.

---

### 1.9 Reports & Analytics

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/analytics/dashboard` | Dashboard summary metrics (cached, 5-min TTL). | VIEWER |
| `GET` | `/analytics/revenue` | Revenue by period. Params: `from`, `to`, `groupBy=DAY\|WEEK\|MONTH`. | ACCOUNTANT |
| `GET` | `/reports/aged-receivables` | Aged receivables as of `?asOf=` date. | ACCOUNTANT |
| `GET` | `/reports/tax-summary` | Tax collected grouped by tax rate, for date range. | ACCOUNTANT |
| `GET` | `/reports/revenue` | Revenue report. Params: `from`, `to`. Returns JSON or `?format=csv`. | ACCOUNTANT |
| `GET` | `/reports/client-statement/{clientId}` | Full statement for client. Params: `from`, `to`. Returns JSON or `?format=pdf`. | ACCOUNTANT |

---

### 1.10 Webhooks (Outbound — Tenant-Configured)

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/webhooks` | List registered webhook endpoints. | ADMIN |
| `POST` | `/webhooks` | Register new endpoint. Body: `{url, eventTypes[], description}`. Returns endpoint including signing secret (shown once only). | ADMIN |
| `GET` | `/webhooks/{id}` | Get endpoint configuration (signing secret NOT returned after creation). | ADMIN |
| `PUT` | `/webhooks/{id}` | Update endpoint URL or subscribed events. | ADMIN |
| `DELETE` | `/webhooks/{id}` | Remove endpoint. | ADMIN |
| `POST` | `/webhooks/{id}/test` | Send a test event payload to the endpoint. | ADMIN |
| `GET` | `/webhooks/{id}/deliveries` | Paginated delivery log for this endpoint. | ADMIN |

---

### 1.11 Audit Log

| Method | Path | Description | Min Role |
|--------|------|-------------|----------|
| `GET` | `/audit-log` | Paginated audit entries. Filter: `entityType`, `entityId`, `actorUserId`, `from`, `to`. | ACCOUNTANT |
| `GET` | `/audit-log/{id}` | Get single audit entry with full state snapshots. | ACCOUNTANT |

---

### 1.12 Stripe Webhooks (Inbound)

| Method | Path | Description | Auth |
|--------|------|-------------|------|
| `POST` | `/stripe/webhook` | Receives Stripe events. Validates `Stripe-Signature` header before processing. Must return 200 within 10s. | Stripe-Signature |

---

## 2. Authentication and Authorization Model

### 2.1 JWT Structure

**Access Token (15-minute expiry):**
```json
{
  "sub": "usr_01HXYZ",
  "tenantId": "ten_01HABC",
  "role": "ACCOUNTANT",
  "email": "maria@acme.com",
  "iat": 1700000000,
  "exp": 1700000900,
  "jti": "tok_01HJKL"
}
```

**Refresh Token (30-day expiry):**
- Stored as an HttpOnly, Secure, SameSite=Strict cookie named `__porefresh`.
- Also stored in the `refresh_tokens` table (hashed) to allow revocation.
- On use, the old refresh token is invalidated and a new one is issued (rotation).

### 2.2 Token Validation Flow

```
Request → Extract Bearer token from Authorization header
        → Verify JWT signature (HS256, secret from environment)
        → Check exp claim
        → Check jti against revoked_tokens set in Redis (O(1) lookup)
        → Extract tenantId, userId, role → inject into SecurityContext
        → Proceed to controller
```

Revoked JTIs are stored in Redis with TTL = remaining token lifetime. This avoids DB lookups on every request while still allowing immediate revocation.

### 2.3 Role Permission Matrix

| Operation | OWNER | ADMIN | ACCOUNTANT | VIEWER |
|-----------|-------|-------|------------|--------|
| View invoices/clients/reports | ✓ | ✓ | ✓ | ✓ |
| Create/edit invoices | ✓ | ✓ | ✓ | ✗ |
| Send invoices | ✓ | ✓ | ✓ | ✗ |
| Void invoices | ✓ | ✓ | ✓ | ✗ |
| Refund payments | ✓ | ✓ | ✗ | ✗ |
| Manage clients | ✓ | ✓ | ✓ | ✗ |
| Manage recurring schedules | ✓ | ✓ | View only | ✗ |
| Invite users | ✓ | ✓ (ACCOUNTANT/VIEWER only) | ✗ | ✗ |
| Change user roles | ✓ | ✗ | ✗ | ✗ |
| Deactivate users | ✓ | ✗ | ✗ | ✗ |
| Manage tenant settings | ✓ | ✗ | ✗ | ✗ |
| Manage webhooks | ✓ | ✓ | ✗ | ✗ |
| View audit log | ✓ | ✗ | ✓ | ✗ |
| Export reports (CSV/PDF) | ✓ | ✓ | ✓ | ✗ |
| Delete tenant | ✓ | ✗ | ✗ | ✗ |

### 2.4 Tenant Isolation Enforcement

All Spring service methods are annotated with a custom `@TenantScoped` aspect that:

1. Extracts `tenantId` from the current `SecurityContext`.
2. Injects it as a mandatory parameter to all repository calls.
3. Validates that any entity ID passed in the request (e.g., `clientId`, `invoiceId`) belongs to the current tenant before proceeding.

```java
// Example enforcement in service layer
public Invoice getInvoice(String invoiceId) {
    String tenantId = SecurityContextHolder.getTenantId();
    return invoiceRepository.findByIdAndTenantId(invoiceId, tenantId)
        .orElseThrow(() -> new EntityNotFoundException("Invoice not found"));
    // Note: 404 is returned even for cross-tenant requests to prevent ID enumeration
}
```

---

## 3. Database Schema

Database: **PostgreSQL 16**. UUIDs generated using `gen_random_uuid()`. All timestamps are `TIMESTAMPTZ` stored in UTC. Soft deletes use `deleted_at` nullable timestamp.

### 3.1 Core Tables

#### `tenants`
```sql
CREATE TABLE tenants (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                    VARCHAR(200) NOT NULL,
    subdomain               VARCHAR(63) NOT NULL UNIQUE,
    stripe_account_id       VARCHAR(100) UNIQUE,
    stripe_onboarding_done  BOOLEAN NOT NULL DEFAULT false,
    logo_url                VARCHAR(500),
    primary_color           CHAR(7),                      -- hex e.g. #1E40AF
    default_currency        CHAR(3) NOT NULL DEFAULT 'USD',
    default_payment_terms   SMALLINT NOT NULL DEFAULT 30, -- days
    invoice_number_prefix   VARCHAR(20) NOT NULL DEFAULT 'INV-',
    invoice_number_next_seq INTEGER NOT NULL DEFAULT 1,
    tax_number              VARCHAR(100),
    address_line1           VARCHAR(200),
    address_line2           VARCHAR(200),
    city                    VARCHAR(100),
    state                   VARCHAR(100),
    postal_code             VARCHAR(20),
    country_code            CHAR(2),
    timezone                VARCHAR(60) NOT NULL DEFAULT 'UTC',
    status                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE, SUSPENDED, DELETED
    deleted_at              TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

#### `users`
```sql
CREATE TABLE users (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    email               VARCHAR(320) NOT NULL,
    password_hash       VARCHAR(72) NOT NULL,       -- bcrypt output, always 60 chars but store 72 for safety
    full_name           VARCHAR(200) NOT NULL,
    role                VARCHAR(20) NOT NULL,        -- OWNER, ADMIN, ACCOUNTANT, VIEWER
    status              VARCHAR(20) NOT NULL DEFAULT 'INVITED', -- INVITED, ACTIVE, DEACTIVATED
    invited_by_user_id  UUID REFERENCES users(id),
    invite_token_hash   VARCHAR(64),
    invite_expires_at   TIMESTAMPTZ,
    last_login_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(tenant_id, email)
);
CREATE INDEX idx_users_tenant ON users(tenant_id);
CREATE INDEX idx_users_email ON users(email);
```

#### `clients`
```sql
CREATE TABLE clients (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants(id),
    company_name            VARCHAR(200) NOT NULL,
    contact_name            VARCHAR(200),
    email                   VARCHAR(320) NOT NULL,
    phone                   VARCHAR(50),
    address_line1           VARCHAR(200),
    address_line2           VARCHAR(200),
    city                    VARCHAR(100),
    state                   VARCHAR(100),
    postal_code             VARCHAR(20),
    country_code            CHAR(2),
    tax_number              VARCHAR(100),              -- encrypted at application layer
    currency_override       CHAR(3),
    payment_terms_override  SMALLINT,
    stripe_customer_id      VARCHAR(100),              -- Stripe Customer object ID
    internal_notes          TEXT,
    status                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, ARCHIVED
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_clients_tenant ON clients(tenant_id);
CREATE INDEX idx_clients_email ON clients(tenant_id, email);
```

#### `invoices`
```sql
CREATE TABLE invoices (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants(id),
    client_id               UUID REFERENCES clients(id),
    invoice_number          VARCHAR(50) NOT NULL,
    status                  VARCHAR(25) NOT NULL DEFAULT 'DRAFT',
    issue_date              DATE NOT NULL,
    due_date                DATE NOT NULL,
    currency                CHAR(3) NOT NULL,
    subtotal                NUMERIC(18, 6) NOT NULL DEFAULT 0,
    discount_type           VARCHAR(10),               -- PERCENTAGE, FLAT, null
    discount_value          NUMERIC(18, 6),
    discount_amount         NUMERIC(18, 6) NOT NULL DEFAULT 0,  -- computed
    tax_total               NUMERIC(18, 6) NOT NULL DEFAULT 0,  -- computed
    total                   NUMERIC(18, 6) NOT NULL DEFAULT 0,  -- computed
    amount_paid             NUMERIC(18, 6) NOT NULL DEFAULT 0,
    balance_due             NUMERIC(18, 6) GENERATED ALWAYS AS (total - amount_paid) STORED,
    po_reference            VARCHAR(100),
    notes                   TEXT,
    internal_notes          TEXT,
    client_snapshot         JSONB NOT NULL,             -- snapshot of client billing details at send time
    sent_at                 TIMESTAMPTZ,
    viewed_at               TIMESTAMPTZ,
    paid_at                 TIMESTAMPTZ,
    overdue_at              TIMESTAMPTZ,
    void_at                 TIMESTAMPTZ,
    void_reason             VARCHAR(200),
    pdf_s3_key              VARCHAR(500),
    pdf_version_hash        VARCHAR(64),
    payment_link_token      VARCHAR(500),
    payment_link_expires_at TIMESTAMPTZ,
    recurring_schedule_id   UUID,                       -- FK set after recurring_schedules table created
    created_by_user_id      UUID REFERENCES users(id),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(tenant_id, invoice_number)
);
CREATE INDEX idx_invoices_tenant        ON invoices(tenant_id);
CREATE INDEX idx_invoices_client        ON invoices(tenant_id, client_id);
CREATE INDEX idx_invoices_status        ON invoices(tenant_id, status);
CREATE INDEX idx_invoices_due_date      ON invoices(due_date) WHERE status IN ('SENT', 'VIEWED', 'PARTIALLY_PAID');
CREATE INDEX idx_invoices_paid_at       ON invoices(tenant_id, paid_at) WHERE status = 'PAID';
```

#### `invoice_line_items`
```sql
CREATE TABLE invoice_line_items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id      UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    description     VARCHAR(500) NOT NULL,
    quantity        NUMERIC(12, 6) NOT NULL,
    unit_price      NUMERIC(18, 6) NOT NULL,
    unit            VARCHAR(20),
    tax_rate_id     UUID REFERENCES tax_rates(id),
    tax_rate_snap   NUMERIC(8, 4),       -- snapshot of rate at invoice creation time
    line_total      NUMERIC(18, 6) GENERATED ALWAYS AS (quantity * unit_price) STORED,
    sort_order      SMALLINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_line_items_invoice ON invoice_line_items(invoice_id);
```

#### `tax_rates`
```sql
CREATE TABLE tax_rates (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants(id),
    name            VARCHAR(100) NOT NULL,
    rate_percent    NUMERIC(8, 4) NOT NULL,
    is_inclusive    BOOLEAN NOT NULL DEFAULT false,
    is_default      BOOLEAN NOT NULL DEFAULT false,
    is_deleted      BOOLEAN NOT NULL DEFAULT false,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_tax_rates_tenant ON tax_rates(tenant_id) WHERE is_deleted = false;
```

#### `payment_records`
```sql
CREATE TABLE payment_records (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id                  UUID NOT NULL REFERENCES invoices(id),
    tenant_id                   UUID NOT NULL REFERENCES tenants(id),
    amount                      NUMERIC(18, 6) NOT NULL,
    currency                    CHAR(3) NOT NULL,
    payment_method_type         VARCHAR(50),        -- card, ach_debit, sepa_debit, manual, etc.
    stripe_payment_intent_id    VARCHAR(100) UNIQUE,
    stripe_charge_id            VARCHAR(100),
    is_refund                   BOOLEAN NOT NULL DEFAULT false,
    refunded_payment_id         UUID REFERENCES payment_records(id),
    recorded_at                 TIMESTAMPTZ NOT NULL DEFAULT now(),
    recorded_by_user_id         UUID REFERENCES users(id),   -- null = Stripe webhook
    notes                       VARCHAR(500)
);
CREATE INDEX idx_payments_invoice ON payment_records(invoice_id);
CREATE INDEX idx_payments_tenant  ON payment_records(tenant_id, recorded_at);
CREATE INDEX idx_payments_stripe  ON payment_records(stripe_payment_intent_id);
```

#### `recurring_schedules`
```sql
CREATE TABLE recurring_schedules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants(id),
    client_id               UUID NOT NULL REFERENCES clients(id),
    cycle_type              VARCHAR(20) NOT NULL,   -- WEEKLY, MONTHLY, QUARTERLY, ANNUAL, CUSTOM
    cycle_interval_days     SMALLINT,               -- used only for CUSTOM type
    start_date              DATE NOT NULL,
    end_date                DATE,
    next_run_date           DATE NOT NULL,
    auto_send               BOOLEAN NOT NULL DEFAULT true,
    auto_charge             BOOLEAN NOT NULL DEFAULT false,
    template_data           JSONB NOT NULL,         -- serialized invoice template
    status                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE, PAUSED, COMPLETED, CANCELLED
    cycles_completed        INTEGER NOT NULL DEFAULT 0,
    last_run_at             TIMESTAMPTZ,
    last_run_invoice_id     UUID REFERENCES invoices(id),
    created_by_user_id      UUID REFERENCES users(id),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_recurring_next_run ON recurring_schedules(next_run_date) WHERE status = 'ACTIVE';
CREATE INDEX idx_recurring_tenant   ON recurring_schedules(tenant_id);
```

#### `webhook_endpoints`
```sql
CREATE TABLE webhook_endpoints (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    url                 VARCHAR(2000) NOT NULL,
    description         VARCHAR(200),
    signing_secret_hash VARCHAR(64) NOT NULL,   -- SHA-256 of the raw secret
    signing_secret_enc  TEXT NOT NULL,          -- AES-256 encrypted raw secret (for delivery signing)
    event_types         TEXT[] NOT NULL,
    is_active           BOOLEAN NOT NULL DEFAULT true,
    failure_count       SMALLINT NOT NULL DEFAULT 0,
    last_triggered_at   TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_webhooks_tenant ON webhook_endpoints(tenant_id);
```

#### `webhook_deliveries`
```sql
CREATE TABLE webhook_deliveries (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    endpoint_id     UUID NOT NULL REFERENCES webhook_endpoints(id),
    event_type      VARCHAR(100) NOT NULL,
    payload         JSONB NOT NULL,
    response_status SMALLINT,
    response_body   TEXT,
    attempt_number  SMALLINT NOT NULL DEFAULT 1,
    next_retry_at   TIMESTAMPTZ,
    delivered_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_wh_deliveries_endpoint ON webhook_deliveries(endpoint_id, delivered_at DESC);
```

#### `audit_log`
```sql
CREATE TABLE audit_log (
    id              BIGSERIAL PRIMARY KEY,        -- bigserial for append-only performance
    tenant_id       UUID NOT NULL,                -- no FK; log survives tenant deletion
    entity_type     VARCHAR(50) NOT NULL,
    entity_id       UUID NOT NULL,
    action          VARCHAR(100) NOT NULL,
    actor_user_id   UUID,
    actor_email     VARCHAR(320),
    actor_type      VARCHAR(20) NOT NULL DEFAULT 'USER',  -- USER, SYSTEM, STRIPE_WEBHOOK
    ip_address      INET,
    previous_state  JSONB,
    new_state       JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- Partitioned by created_at (monthly partitions recommended for large tenants)
CREATE INDEX idx_audit_tenant_time   ON audit_log(tenant_id, created_at DESC);
CREATE INDEX idx_audit_entity        ON audit_log(entity_type, entity_id);
CREATE INDEX idx_audit_actor         ON audit_log(tenant_id, actor_user_id);
```

**Constraint:** No `UPDATE` or `DELETE` permission granted to application DB user on `audit_log`. Only `INSERT` and `SELECT` are allowed.

#### `email_log`
```sql
CREATE TABLE email_log (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL,
    recipient_email     VARCHAR(320) NOT NULL,
    template_type       VARCHAR(100) NOT NULL,
    subject             VARCHAR(500),
    sendgrid_message_id VARCHAR(100),
    status              VARCHAR(30) NOT NULL DEFAULT 'QUEUED', -- QUEUED, SENT, DELIVERED, BOUNCED, FAILED
    error_message       TEXT,
    sent_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_email_log_tenant ON email_log(tenant_id, created_at DESC);
```

#### `refresh_tokens`
```sql
CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id),
    token_hash      VARCHAR(64) NOT NULL UNIQUE,    -- SHA-256 of the raw token
    expires_at      TIMESTAMPTZ NOT NULL,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_user ON refresh_tokens(user_id);
```

### 3.2 Entity Relationship Summary

```
tenants ──< users               (one tenant has many users)
tenants ──< clients             (one tenant has many clients)
tenants ──< tax_rates
tenants ──< invoices
tenants ──< recurring_schedules
tenants ──< webhook_endpoints
tenants ──< audit_log           (denormalized tenant_id; no FK)

invoices ──< invoice_line_items  (cascade delete)
invoices ──< payment_records
invoice_line_items >── tax_rates (nullable)
recurring_schedules >── clients
recurring_schedules ──< invoices (recurring_schedule_id FK on invoices)

webhook_endpoints ──< webhook_deliveries
users ──< refresh_tokens
```

---

## 4. Stripe Integration Details

### 4.1 Stripe Connect Architecture

PayOrbit uses **Stripe Connect Standard** accounts.

- **Platform account:** PayOrbit's own Stripe account, used for Connect management.
- **Connected accounts:** One per tenant, created during onboarding.
- All API calls that touch a tenant's money use the `Stripe-Account: acct_xxx` header.
- Stripe Platform fees (V2): application fee can be added to PaymentIntents at the platform level.

**Onboarding flow:**
```
POST /auth/register
  → Create Tenant in DB
  → stripe.accounts.create({type: 'standard'})
  → Store stripe_account_id on Tenant
  → stripe.accountLinks.create({account, refresh_url, return_url, type: 'account_onboarding'})
  → Return accountLink.url to frontend
  → Frontend redirects user to Stripe onboarding
  → User returns to return_url
  → GET /tenant/stripe-onboarding-url checks account.charges_enabled
```

### 4.2 One-Time Payment — Checkout Session

**Request:** `POST /pay/{invoiceToken}/checkout-session`

**Server-side logic:**
```java
SessionCreateParams params = SessionCreateParams.builder()
    .setMode(SessionCreateParams.Mode.PAYMENT)
    .setCustomer(client.getStripeCustomerId())  // null if not saved
    .addLineItem(SessionCreateParams.LineItem.builder()
        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
            .setCurrency(invoice.getCurrency().toLowerCase())
            .setUnitAmountDecimal(invoice.getBalanceDue().multiply(BigDecimal.valueOf(100)))
            .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                .setName("Invoice " + invoice.getInvoiceNumber())
                .build())
            .build())
        .setQuantity(1L)
        .build())
    .setSuccessUrl("https://payorbit.io/pay/" + invoiceToken + "/success?session_id={CHECKOUT_SESSION_ID}")
    .setCancelUrl("https://payorbit.io/pay/" + invoiceToken)
    .putMetadata("invoice_id", invoice.getId().toString())
    .putMetadata("tenant_id", tenant.getId().toString())
    .build();

Session session = Session.create(params, stripeAccountRequestOptions(tenant));
```

**Key rules:**
- Amount is always `balance_due`, not the full `total` (supports partial payments already recorded).
- Amount is converted to smallest currency unit (cents for USD, pence for GBP, etc.).
- Zero-decimal currencies (JPY, KRW) must NOT be multiplied by 100.
- Minimum charge amount per currency must be validated before creating session (Stripe enforces minimums; $0.50 USD, £0.30 GBP, etc.).

### 4.3 Stripe Webhook Event Handling

**Registered events (in Stripe Dashboard):**

| Event | Handler Action |
|-------|----------------|
| `payment_intent.succeeded` | Create PaymentRecord; update invoice status to PAID or PARTIALLY_PAID; send confirmation emails; invalidate cache |
| `payment_intent.payment_failed` | Log failure; if recurring charge, trigger retry logic; notify tenant owner |
| `checkout.session.completed` | Secondary handler to confirm session completion (idempotent with payment_intent.succeeded) |
| `charge.refunded` | Create refund PaymentRecord; update invoice status to REFUNDED |
| `account.updated` | Check `charges_enabled` + `payouts_enabled`; update tenant `stripe_onboarding_done` flag |
| `account.application.deauthorized` | Disable tenant's ability to send invoices; notify owner |

**Webhook endpoint implementation:**
```java
@PostMapping("/stripe/webhook")
public ResponseEntity<Void> handleStripeWebhook(
        @RequestBody String payload,
        @RequestHeader("Stripe-Signature") String sigHeader) {

    Event event;
    try {
        event = Webhook.constructEvent(payload, sigHeader, stripeWebhookSecret);
    } catch (SignatureVerificationException e) {
        log.warn("Invalid Stripe webhook signature");
        return ResponseEntity.status(400).build();
    }

    // Idempotency check
    if (processedEventRepository.existsByStripeEventId(event.getId())) {
        return ResponseEntity.ok().build();
    }

    webhookEventDispatcher.dispatch(event);  // async, returns immediately
    return ResponseEntity.ok().build();
}
```

**Idempotency:** Every processed Stripe event ID is stored in a `stripe_processed_events` table (columns: `stripe_event_id VARCHAR(100) PRIMARY KEY`, `processed_at TIMESTAMPTZ`). Duplicate deliveries are silently acknowledged.

### 4.4 Saving Payment Methods for Auto-Charge

When `autoCharge=true` is enabled on a recurring schedule:

1. On first invoice generation, if client has no `stripe_customer_id`:  
   `stripe.customers.create({email, name, metadata: {payorbit_client_id}}, {stripeAccount})`  
   Store returned `customer.id` on the `clients` record.

2. A Stripe SetupIntent is created and the client is directed to a setup page to save their payment method.  
   `stripe.setupIntents.create({customer, usage: 'off_session'}, {stripeAccount})`

3. On `setup_intent.succeeded` webhook: store `payment_method.id` as client's `stripe_default_pm_id`.

4. On recurring charge:  
   ```java
   PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
       .setAmount(amountInSmallestUnit)
       .setCurrency(currency)
       .setCustomer(stripeCustomerId)
       .setPaymentMethod(stripeDefaultPmId)
       .setOffSession(true)
       .setConfirm(true)
       .putMetadata("invoice_id", invoiceId)
       .build();
   ```

5. On `requires_action` result: send email to client to authenticate (3DS); do not retry automatically.

### 4.5 Refund Processing

```java
RefundCreateParams params = RefundCreateParams.builder()
    .setPaymentIntent(paymentRecord.getStripePaymentIntentId())
    // omit .setAmount() for full refund; include for partial
    .putMetadata("refunded_by_user_id", userId)
    .build();
Refund refund = Refund.create(params, stripeAccountRequestOptions(tenant));
```

Refund confirmation is received via `charge.refunded` webhook, not inferred from the API response.

---

## 5. Email System Requirements

### 5.1 Email Provider Configuration

- **Provider:** SendGrid (via `sendgrid-java` SDK)
- **Sender domain:** `mail.payorbit.io` with SPF, DKIM (`s1._domainkey`), and DMARC (`p=quarantine`) records
- **From address:** `{tenantName} via PayOrbit <noreply@mail.payorbit.io>`
- **Reply-to:** Tenant's configured reply-to email (defaults to OWNER's email)

### 5.2 Transactional Email Templates

All templates are stored as SendGrid Dynamic Templates. Template IDs are stored in application configuration.

#### Template: `INVOICE_SENT`
**To:** Client email  
**Subject:** `Invoice {{invoice_number}} from {{business_name}} — {{amount}} due {{due_date}}`  
**Variables:** `invoice_number`, `business_name`, `client_name`, `amount`, `currency`, `due_date`, `pay_now_url`, `invoice_pdf_url`, `logo_url`, `primary_color`  
**Required elements:** Pay Now button (CTA), invoice summary table (description, amount, due date), PDF download link, unsubscribe link

#### Template: `PAYMENT_RECEIPT_CLIENT`
**To:** Client email  
**Subject:** `Payment received — Invoice {{invoice_number}}`  
**Variables:** `invoice_number`, `business_name`, `client_name`, `amount_paid`, `payment_date`, `remaining_balance`, `receipt_url`

#### Template: `PAYMENT_RECEIVED_OWNER`
**To:** Invoice creator + tenant OWNER  
**Subject:** `Payment of {{amount}} received for Invoice {{invoice_number}}`  
**Variables:** `invoice_number`, `client_name`, `amount`, `payment_method`, `invoice_url`

#### Template: `PAYMENT_FAILED`
**To:** Tenant OWNER  
**Subject:** `Auto-charge failed for Invoice {{invoice_number}}`  
**Variables:** `invoice_number`, `client_name`, `amount`, `failure_reason`, `retry_date`, `invoice_url`, `attempt_number`

#### Template: `OVERDUE_REMINDER`
**To:** Client email (CC tenant OWNER)  
**Subject:** `Invoice {{invoice_number}} is {{days_overdue}} days overdue — Action required`  
**Variables:** `invoice_number`, `business_name`, `client_name`, `amount_due`, `days_overdue`, `original_due_date`, `pay_now_url`, `logo_url`, `primary_color`

#### Template: `RECURRING_INVOICE_GENERATED`
**To:** Tenant OWNER + schedule creator  
**Subject:** `Recurring invoice generated — {{invoice_number}} for {{client_name}}`  
**Variables:** `invoice_number`, `client_name`, `amount`, `due_date`, `invoice_url`, `schedule_name`

#### Template: `USER_INVITE`
**To:** Invited user  
**Subject:** `You've been invited to join {{business_name}} on PayOrbit`  
**Variables:** `inviter_name`, `business_name`, `role`, `accept_url`, `expires_at`

#### Template: `PASSWORD_RESET`
**To:** User  
**Subject:** `Reset your PayOrbit password`  
**Variables:** `full_name`, `reset_url`, `expires_in_minutes`

### 5.3 Email Queue and Retry

- Emails are dispatched asynchronously via an internal `EmailQueueService` backed by a `email_queue` table (not a separate message broker in V1).
- Schema: `id`, `tenant_id`, `template_type`, `to_address`, `template_variables (JSONB)`, `status`, `attempt_count`, `next_retry_at`, `created_at`.
- A Spring scheduled task polls `email_queue` every 30 seconds for rows where `status=PENDING AND next_retry_at <= now()`.
- On SendGrid API failure: retry at +10min, +30min, +1hr (3 attempts). After 3 failures: status=`FAILED`, tenant owner alerted.
- Successful send: status=`SENT`, `email_log` record written.

### 5.4 Overdue Reminder Scheduling

The overdue reminder schedule is configurable per tenant with defaults:

| Reminder | Timing | Notes |
|----------|--------|-------|
| First reminder | 1 day after due date | Only if invoice is still unpaid |
| Second reminder | 3 days after due date | — |
| Third reminder | 7 days after due date | — |
| Final notice | 14 days after due date | Marked as "Final Notice" in subject |

Client email addresses in the `email_suppressions` table (populated from SendGrid unsubscribe events) are never sent reminders.

---

## 6. Recurring Billing Engine Requirements

### 6.1 Scheduler Design

- Spring `@Scheduled(cron = "0 5 0 * * *")` — runs at 00:05 UTC daily.
- Queries: `SELECT * FROM recurring_schedules WHERE status = 'ACTIVE' AND next_run_date <= CURRENT_DATE`.
- Each schedule is processed in its own transaction to prevent one failure from blocking others.
- In multi-instance deployments: distributed lock via `SELECT ... FOR UPDATE SKIP LOCKED` on the `recurring_schedules` table to prevent duplicate processing.

### 6.2 Invoice Generation Algorithm

```
For each due schedule:
  1. BEGIN TRANSACTION
  2. Lock schedule row: SELECT ... FOR UPDATE
  3. Validate: client is ACTIVE; template_data is valid; tenant stripe_onboarding_done=true
  4. Generate next invoice number: UPDATE tenants SET invoice_number_next_seq = invoice_number_next_seq + 1 RETURNING; build number string
  5. Interpolate template variables ({{MONTH}}, {{YEAR}}, etc.)
  6. INSERT into invoices (status=DRAFT)
  7. INSERT into invoice_line_items
  8. Compute totals (subtotal, discount, tax, total)
  9. If autoSend=true: transition to SENT, generate payment link token, queue INVOICE_SENT email
  10. If autoCharge=true AND client has stripe_default_pm_id: attempt Stripe charge (see §4.4)
  11. Update schedule: cycles_completed++; last_run_at=now(); last_run_invoice_id=new_invoice_id; next_run_date=compute_next()
  12. Check if schedule should complete: if end_date != null AND next_run_date > end_date → status=COMPLETED
  13. Write audit log entry (actor_type=SYSTEM)
  14. COMMIT
```

### 6.3 Next Run Date Computation

```java
public LocalDate computeNextRunDate(LocalDate current, RecurringSchedule schedule) {
    return switch (schedule.getCycleType()) {
        case WEEKLY   -> current.plusWeeks(1);
        case MONTHLY  -> {
            LocalDate next = current.plusMonths(1);
            // Clamp to last day of month if start day doesn't exist
            int targetDay = schedule.getStartDate().getDayOfMonth();
            yield next.withDayOfMonth(Math.min(targetDay, next.lengthOfMonth()));
        }
        case QUARTERLY -> current.plusMonths(3);
        case ANNUAL    -> current.plusYears(1);
        case CUSTOM    -> current.plusDays(schedule.getCycleIntervalDays());
    };
}
```

### 6.4 Auto-Charge Retry Logic

| Attempt | Timing | Trigger |
|---------|--------|---------|
| 1 (initial) | At generation time (next_run_date) | Stripe PaymentIntent confirm |
| 2 | +3 days from initial attempt | Scheduled retry job |
| 3 | +7 days from initial attempt | Scheduled retry job |
| Final | After attempt 3 fails | Invoice → OVERDUE; notify owner; no further retries |

The `invoice_charge_attempts` table tracks retries:
```sql
CREATE TABLE invoice_charge_attempts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id      UUID NOT NULL REFERENCES invoices(id),
    attempt_number  SMALLINT NOT NULL,
    attempted_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    stripe_error    VARCHAR(200),
    next_retry_at   TIMESTAMPTZ,
    status          VARCHAR(20) NOT NULL  -- PENDING, SUCCEEDED, FAILED
);
```

### 6.5 Grace Period

An invoice is not moved to OVERDUE immediately on the due date. A 48-hour grace period is applied. The OVERDUE transition job runs at 00:05 UTC and queries:

```sql
UPDATE invoices
SET status = 'OVERDUE', overdue_at = now()
WHERE status IN ('SENT', 'VIEWED', 'PARTIALLY_PAID')
  AND due_date < CURRENT_DATE - INTERVAL '2 days'
  AND tenant_id IN (SELECT id FROM tenants WHERE status = 'ACTIVE');
```

---

## 7. Caching Strategy

All caching uses **Redis 7** with the Spring Data Redis `RedisTemplate` and a JSON value serializer.

### 7.1 Cache Definitions

| Cache Key Pattern | TTL | Invalidation Trigger | Content |
|-------------------|-----|----------------------|---------|
| `dashboard:{tenantId}` | 5 min | Any invoice state change, payment recorded | Full dashboard metric DTO |
| `invoice:{tenantId}:{invoiceId}` | 10 min | Invoice updated/state changed | Invoice detail DTO |
| `invoice-list:{tenantId}:{filterHash}` | 2 min | Any invoice in tenant modified | Paginated invoice list |
| `client:{tenantId}:{clientId}` | 15 min | Client updated | Client detail DTO |
| `tax-rates:{tenantId}` | 30 min | Tax rate created/updated/deleted | List of tax rates |
| `pdf:{invoiceId}:{versionHash}` | Permanent (S3 key stored on invoice) | Invoice re-drafted after edit | S3 presigned URL (1hr expiry) |
| `revoked-jwt:{jti}` | Remaining token TTL | Token revoked | Marker value `"1"` |

### 7.2 Cache-Aside Pattern

```java
public DashboardMetrics getDashboardMetrics(String tenantId) {
    String cacheKey = "dashboard:" + tenantId;
    DashboardMetrics cached = redisTemplate.opsForValue().get(cacheKey);
    if (cached != null) return cached;

    DashboardMetrics metrics = computeDashboardMetrics(tenantId);  // DB queries
    redisTemplate.opsForValue().set(cacheKey, metrics, Duration.ofMinutes(5));
    return metrics;
}
```

### 7.3 Cache Invalidation

All invalidations are performed synchronously within the same service transaction using a `CacheEvictionService`:

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onInvoiceStateChanged(InvoiceStateChangedEvent event) {
    redisTemplate.delete("dashboard:" + event.getTenantId());
    redisTemplate.delete("invoice:" + event.getTenantId() + ":" + event.getInvoiceId());
    redisTemplate.delete(buildListKeyPattern(event.getTenantId()));  // wildcard delete
}
```

### 7.4 Redis Unavailability Handling

If Redis is unreachable, all cache operations silently fail (logged at WARN level) and the application falls back to direct DB queries. Redis is a performance layer only — no business logic depends on it.

---

## 8. Security Requirements

### 8.1 Transport Security

- TLS 1.2 minimum; TLS 1.3 preferred on all endpoints.
- HSTS header: `Strict-Transport-Security: max-age=63072000; includeSubDomains; preload`
- Certificate: ACM / Let's Encrypt managed certificate, auto-renewed.

### 8.2 Password Security

- **Hashing:** bcrypt, cost factor 12 (approx 250ms on reference hardware).
- **Minimum requirements:** 10 characters, 1 uppercase, 1 digit, 1 special character (`!@#$%^&*()-_=+`).
- **Breach detection (V2 roadmap):** HaveIBeenPwned k-anonymity API check on registration.
- **Reset token:** 32-byte random value (`SecureRandom`), stored as SHA-256 hash in DB, expires 30 minutes.

### 8.3 PCI DSS Compliance

PayOrbit targets **SAQ A** (Merchant outsources all card payment functions to Stripe):

- No card data is ever transmitted to or through PayOrbit servers.
- Payment UI uses Stripe.js / Stripe Elements or Stripe-hosted Checkout.
- No card numbers, CVCs, or full PANs appear in PayOrbit logs, DB, or memory.
- Quarterly external vulnerability scans required (ASV).
- Annual self-assessment questionnaire (SAQ A) completed by Security Officer.

### 8.4 Field-Level Encryption

Sensitive PII stored encrypted using AES-256-GCM:

| Entity | Encrypted Fields |
|--------|-----------------|
| `clients` | `email`, `phone`, `tax_number` |
| `users` | `email` |

Encryption key stored in AWS Secrets Manager (or equivalent). Key rotation supported via envelope encryption. Encrypted fields are stored as `TEXT` in PostgreSQL; the application layer encrypts before INSERT and decrypts after SELECT.

**Trade-off:** Encrypted fields cannot be indexed for exact-match search. Search is implemented by maintaining a separate `client_email_tokens` table storing a deterministic HMAC-SHA256 token of the email for lookup.

### 8.5 Injection Prevention

- All database access via Spring Data JPA / named queries — no string-concatenated SQL.
- Input validation via Jakarta Bean Validation (`@Valid`) on all request DTOs.
- HTML sanitisation using OWASP Java HTML Sanitizer on any user-supplied text stored and later rendered (invoice notes, client notes).

### 8.6 Content Security Policy

```
Content-Security-Policy:
  default-src 'self';
  script-src 'self' https://js.stripe.com;
  frame-src https://js.stripe.com https://hooks.stripe.com;
  style-src 'self' 'unsafe-inline';
  img-src 'self' data: https://*.payorbit.io https://storage.googleapis.com;
  connect-src 'self' https://api.stripe.com;
```

### 8.7 CSRF Protection

- All state-mutating API endpoints require `Content-Type: application/json` (prevents form-based CSRF).
- Session cookies (`__porefresh`) are `SameSite=Strict; Secure; HttpOnly`.
- Public payment endpoints (`/pay/*`) are stateless and CSRF-exempt.

### 8.8 Secrets Management

| Secret | Storage | Rotation |
|--------|---------|----------|
| JWT signing secret | AWS Secrets Manager | Manual; dual-key window during rotation |
| DB password | AWS Secrets Manager | Automated rotation via RDS Lambda |
| Stripe API keys | AWS Secrets Manager | Manual via Stripe Dashboard |
| SendGrid API key | AWS Secrets Manager | Manual |
| Webhook signing secrets | DB (AES-256 encrypted) | Per-endpoint, regenerated on request |
| Redis password | AWS Secrets Manager | Manual |

### 8.9 Audit Log Integrity

- Application DB user has no `UPDATE` or `DELETE` grants on the `audit_log` table.
- Each audit entry includes a SHA-256 hash of `(previous_state_json || new_state_json || created_at)` stored in a `integrity_hash` column, enabling tamper detection.
- Periodic integrity check job verifies hashes for entries in the trailing 24 hours.

### 8.10 Rate Limiting on Auth Endpoints

See [Section 10](#10-rate-limiting-requirements) for implementation details.

---

## 9. Error Handling Patterns

### 9.1 Standard Error Response Shape

All API errors return the following JSON structure:

```json
{
  "error": {
    "code": "INVOICE_NOT_FOUND",
    "message": "Invoice with ID inv_01HXYZ was not found or does not belong to your organisation.",
    "details": [],
    "requestId": "req_01HABC",
    "timestamp": "2025-01-15T10:30:00Z"
  }
}
```

**`details` array** (used for validation errors):
```json
"details": [
  {"field": "lineItems[0].quantity", "message": "must be greater than 0"},
  {"field": "dueDate", "message": "must not be before issueDate"}
]
```

### 9.2 HTTP Status Code Mapping

| Status | Used When |
|--------|-----------|
| `200 OK` | Successful GET, PUT |
| `201 Created` | Successful POST that creates a resource |
| `204 No Content` | Successful DELETE or action with no body |
| `400 Bad Request` | Validation failure, invalid input |
| `401 Unauthorized` | Missing or invalid/expired JWT |
| `403 Forbidden` | Valid JWT but insufficient role for the operation |
| `404 Not Found` | Entity not found (or cross-tenant request, by design) |
| `409 Conflict` | Duplicate unique key (e.g., invoice number already exists) |
| `410 Gone` | Payment link expired or invoice voided |
| `422 Unprocessable Entity` | Business rule violation (e.g., voiding a paid invoice, negative invoice total) |
| `429 Too Many Requests` | Rate limit exceeded |
| `500 Internal Server Error` | Unexpected server error (no sensitive details exposed) |
| `502 Bad Gateway` | Upstream dependency failure (Stripe, SendGrid) |

### 9.3 Business Error Code Catalogue

| Code | HTTP | Meaning |
|------|------|---------|
| `INVOICE_NOT_FOUND` | 404 | Invoice does not exist or belongs to different tenant |
| `INVALID_STATE_TRANSITION` | 422 | Attempted illegal invoice state change |
| `INVOICE_ALREADY_SENT` | 422 | Trying to edit a SENT+ invoice |
| `INVOICE_ALREADY_PAID` | 422 | Trying to void a PAID invoice |
| `INVOICE_NUMBER_DUPLICATE` | 409 | Invoice number already exists in tenant |
| `NEGATIVE_INVOICE_TOTAL` | 422 | Computed total is less than zero |
| `ZERO_LINE_ITEMS_ON_SEND` | 422 | Trying to send invoice with no line items |
| `CLIENT_ARCHIVED` | 422 | Trying to create invoice for archived client |
| `STRIPE_CHARGE_FAILED` | 422 | Stripe returned a declined/error result |
| `STRIPE_ACCOUNT_NOT_READY` | 422 | Tenant's Stripe Connect account not yet verified |
| `PAYMENT_AMOUNT_EXCEEDS_BALANCE` | 422 | Manually recorded payment exceeds balance due |
| `SOLE_OWNER_DEACTIVATION` | 422 | Trying to deactivate the only OWNER |
| `INVITE_TOKEN_EXPIRED` | 410 | Invite link has expired |
| `RESET_TOKEN_EXPIRED` | 410 | Password reset link has expired |
| `RATE_LIMIT_EXCEEDED` | 429 | Too many requests |
| `WEBHOOK_ENDPOINT_LIMIT` | 422 | Tenant has reached the 10-endpoint limit |
| `CURRENCY_MISMATCH` | 422 | Payment currency does not match invoice currency |

### 9.4 Global Exception Handler

Spring `@RestControllerAdvice` handles:

```java
@ExceptionHandler(ConstraintViolationException.class)   // → 400 with field details
@ExceptionHandler(MethodArgumentNotValidException.class) // → 400 with field details
@ExceptionHandler(EntityNotFoundException.class)         // → 404
@ExceptionHandler(BusinessRuleException.class)           // → 422 with domain error code
@ExceptionHandler(AccessDeniedException.class)           // → 403
@ExceptionHandler(StripeException.class)                 // → 502 (masked, logged internally)
@ExceptionHandler(Exception.class)                       // → 500 (stack trace logged, not exposed)
```

All 5xx errors log a full stack trace at `ERROR` level with the `requestId` for correlation.

### 9.5 Stripe Failure Handling

| Stripe Error Type | Application Response |
|-------------------|----------------------|
| `card_error` (e.g., declined) | Return 422 with `STRIPE_CHARGE_FAILED`; include `decline_code` in error details |
| `invalid_request_error` | Log at ERROR; return 502 |
| `authentication_error` | Alert ops; return 502 |
| `api_connection_error` | Retry once after 1s; if still failing, queue for retry; return 502 |
| `rate_limit_error` | Exponential backoff; return 429 |

---

## 10. Rate Limiting Requirements

Rate limiting is implemented at the application layer using a Redis-backed sliding window counter (token bucket algorithm via `bucket4j-spring-boot-starter`).

### 10.1 Rate Limit Tiers

| Endpoint Group | Limit | Window | Key |
|----------------|-------|--------|-----|
| `POST /auth/login` | 5 attempts | 15 minutes | `ip:{ip_address}` |
| `POST /auth/forgot-password` | 3 requests | 60 minutes | `ip:{ip_address}` |
| `POST /auth/reset-password` | 5 attempts | 30 minutes | `token:{reset_token}` |
| `POST /pay/*/checkout-session` | 10 requests | 10 minutes | `ip:{ip_address}` |
| All authenticated API endpoints | 120 requests | 1 minute | `user:{user_id}` |
| `GET /invoices/{id}/pdf` | 20 requests | 5 minutes | `user:{user_id}` |
| `POST /stripe/webhook` | No limit (Stripe IPs only; verified by signature) | — | — |
| `POST /auth/register` | 3 registrations | 1 hour | `ip:{ip_address}` |

### 10.2 Rate Limit Response Headers

All responses include:
```
X-RateLimit-Limit: 120
X-RateLimit-Remaining: 87
X-RateLimit-Reset: 1700001540
```

On limit exceeded (HTTP 429):
```json
{
  "error": {
    "code": "RATE_LIMIT_EXCEEDED",
    "message": "Too many requests. Please wait before trying again.",
    "retryAfterSeconds": 43
  }
}
```

### 10.3 Auth Endpoint Lockout

After 5 consecutive failed login attempts from the same IP within 15 minutes:
- All subsequent login attempts from that IP return 429 for the remainder of the window.
- A `login_failures` entry is written (columns: `ip_address`, `count`, `window_start`, `locked_until`).
- Account lockout (by email) is NOT implemented in V1 to prevent denial-of-service against known accounts.

### 10.4 Webhook Delivery Outbound Rate Limiting

Outbound webhook delivery (PayOrbit → tenant's endpoint) is rate-limited to 100 deliveries per endpoint per minute to prevent overwhelming tenant-registered URLs. Overflow deliveries are queued.

---

*End of PayOrbit Technical Requirements Document v1.0*

# RevPay — Invoice & Loan Service

> Business-only service for invoice management and loan applications. Enables business accounts to create and track invoices, and apply for business loans with repayment schedules.

---

## Overview

The Invoice & Loan Service provides **business financial operations** exclusive to RevPay business accounts. It handles the full invoice lifecycle (draft → sent → paid/overdue) with customer management, and manages loan applications from submission through approval, disbursement, and EMI repayment tracking.

| Property | Value |
|---|---|
| **Service Name** | `invoice-loan-service` |
| **Internal Port** | `8080` |
| **External Port** | `8085` |
| **Framework** | Spring Boot 3.2.5 + Spring Data JPA |
| **Database** | MySQL — `invoice_loan_db` |
| **Java Version** | 17 |
| **Access** | Business accounts only |

---

## Architecture Role

```
API Gateway (JWT required)
  │  X-Account-Type: BUSINESS  ← enforced
  ▼
Invoice-Loan Service :8085
  │
  ├── Invoice CRUD + lifecycle management
  ├── Loan application + approval workflow
  └── Loan repayment processing (→ Wallet Service)
```

---

## API Endpoints

All endpoints require JWT. Business account type enforced internally.

### Invoices

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/invoices` | Create a new invoice (draft) |
| `GET` | `/api/invoices` | List all invoices with filters |
| `GET` | `/api/invoices/{id}` | Get invoice details |
| `PUT` | `/api/invoices/{id}` | Update invoice (draft only) |
| `DELETE` | `/api/invoices/{id}` | Delete invoice (draft only) |
| `PUT` | `/api/invoices/{id}/send` | Send invoice to customer |
| `PUT` | `/api/invoices/{id}/mark-paid` | Mark invoice as paid manually |
| `GET` | `/api/invoices/summary` | Outstanding invoice summary |
| `GET` | `/api/invoices/overdue` | List overdue invoices |

### Loans

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/loans/apply` | Submit a loan application |
| `GET` | `/api/loans` | List all loan applications |
| `GET` | `/api/loans/{id}` | Get loan details and repayment schedule |
| `GET` | `/api/loans/{id}/schedule` | View full EMI repayment schedule |
| `POST` | `/api/loans/{id}/repay` | Make a loan repayment (simulated) |

---

## Invoice Lifecycle

```
DRAFT → SENT → PAID
          ↓
        OVERDUE (if past due date and unpaid)
          ↓
        CANCELLED (manual)
```

### Invoice Object
```json
{
  "invoiceId": 101,
  "customerName": "Acme Corp",
  "customerEmail": "billing@acme.com",
  "customerAddress": "456 Business Park",
  "lineItems": [
    { "description": "Web Development", "quantity": 10, "unitPrice": 5000, "tax": 18 }
  ],
  "paymentTerms": "Net 30",
  "dueDate": "2026-04-15",
  "totalAmount": 59000,
  "status": "SENT"
}
```

---

## Loan Workflow

```
POST /api/loans/apply
  {
    "loanAmount": 500000,
    "purpose": "Equipment purchase",
    "tenureMonths": 12,
    "monthlyRevenue": 150000
  }

Status flow:
PENDING → APPROVED → (repayments) → CLOSED
        → REJECTED
```

### Loan Details
- EMI calculated automatically: `EMI = P × r × (1+r)^n / ((1+r)^n - 1)`
- Full repayment schedule generated on approval
- Each EMI payment updates loan status and triggers wallet debit

---

## Database Schema (`invoice_loan_db`)

### `invoices`
| Column | Type | Description |
|---|---|---|
| `id` | BIGINT PK | Auto-generated |
| `user_id` | BIGINT | Business owner |
| `customer_name` | VARCHAR(255) | Customer name |
| `customer_email` | VARCHAR(255) | Customer email |
| `due_date` | DATE | Payment due date |
| `total_amount` | DECIMAL(38,2) | Total invoice value |
| `status` | ENUM | DRAFT/SENT/PAID/OVERDUE/CANCELLED |

### `loans`
| Column | Type | Description |
|---|---|---|
| `loan_id` | BIGINT PK | Auto-generated |
| `user_id` | BIGINT | Business owner |
| `loan_amount` | DECIMAL(38,2) | Principal amount |
| `interest_rate` | DECIMAL(38,2) | Annual interest rate |
| `tenure_months` | INT | Loan tenure |
| `emi_amount` | DECIMAL(38,2) | Monthly EMI |
| `status` | ENUM | PENDING/APPROVED/REJECTED/CLOSED |

---

## Getting Started

### Run with Docker
```bash
docker build -t revpay-invoice-loan .
docker run -p 8085:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/invoice_loan_db \
  -e DB_USER=revpay_user \
  -e DB_PASS=revpay_pass \
  -e EUREKA_HOST=eureka-server \
  revpay-invoice-loan
```

### Test — Create Invoice
```bash
curl -X POST http://localhost:8085/api/invoices \
  -H "Content-Type: application/json" \
  -H "X-User-Id: 5" \
  -H "X-Account-Type: BUSINESS" \
  -d '{
    "customerName": "Client ABC",
    "customerEmail": "client@abc.com",
    "dueDate": "2026-04-30",
    "lineItems": [
      { "description": "Consulting", "quantity": 5, "unitPrice": 10000, "tax": 18 }
    ]
  }'
```

---

## Configuration

| Environment Variable | Description |
|---|---|
| `SPRING_DATASOURCE_URL` | MySQL JDBC URL for `invoice_loan_db` |
| `DB_USER` | Database username |
| `DB_PASS` | Database password |
| `EUREKA_HOST` | Eureka server hostname |

---

## Security

- All endpoints validate `X-Account-Type: BUSINESS`
- Personal account users receive `403 Forbidden`
- Users can only manage their own invoices and loans

---

## Inter-Service Communication

| Service | Purpose |
|---|---|
| `wallet-service` | Debit EMI repayment from business wallet |
| `notification-service` | Invoice sent / loan status update alerts |

---

## Project Structure

```
invoice-loan-service/
├── src/main/java/com/revpay/invoiceloanservice/
│   ├── InvoiceLoanServiceApplication.java
│   ├── controller/
│   │   ├── InvoiceController.java
│   │   └── LoanController.java
│   ├── service/
│   │   ├── InvoiceService.java
│   │   └── LoanService.java
│   ├── entity/
│   │   ├── Invoice.java
│   │   └── Loan.java
│   └── repository/
│       ├── InvoiceRepository.java
│       └── LoanRepository.java
├── Dockerfile
└── pom.xml
```

---

## Related Services

- **Wallet Service** — loan repayment debits
- **Notification Service** — invoice and loan event alerts
- **API Gateway** — routes `/api/invoices/**` and `/api/loans/**`

See the main [RevPay Microservices](https://github.com/Conginzant-Java-FSE/RevPay-Frontend) repository for full architecture.

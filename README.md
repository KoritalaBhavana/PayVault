# PayVault

## Fault-Tolerant Digital Wallet & Real-Time Financial Ledger System

PayVault is a microservice-based digital wallet backend designed to provide secure authentication, wallet management, reliable money transfers, transaction traceability, and controlled failure recovery.

The system follows a distributed backend architecture using **Java, Spring Boot, Spring Cloud, Eureka Service Discovery, API Gateway, JWT Authentication, BCrypt, and PostgreSQL**.

---

## Project Overview

Digital wallet systems require more than basic money transfer functionality. A reliable financial backend must provide secure access, accurate wallet balances, transaction visibility, and consistent system state even when an operation fails.

PayVault was designed around the following requirements:

- Secure user authentication
- Password protection using BCrypt
- JWT-based API authorization
- Centralized API routing
- Service discovery
- Wallet and balance management
- Transaction processing
- Transaction traceability
- Transaction status management
- Failure handling and compensation
- Persistent financial data using PostgreSQL
- Independent service-level data ownership

---

## System Architecture

```text
                         ┌─────────────────────┐
                         │       CLIENT        │
                         │     REST Client     │
                         └──────────┬──────────┘
                                    │
                                    ▼
                         ┌─────────────────────┐
                         │     API GATEWAY     │
                         │       :8080         │
                         └──────────┬──────────┘
                                    │
                                    ▼
                         ┌─────────────────────┐
                         │   EUREKA SERVER     │
                         │       :8761         │
                         │  SERVICE DISCOVERY  │
                         └──────────┬──────────┘
                                    │
          ┌─────────────────────────┼─────────────────────────┐
          │                         │                         │
          ▼                         ▼                         ▼
 ┌────────────────┐       ┌────────────────┐       ┌────────────────┐
 │  AUTH SERVICE  │       │  USER SERVICE  │       │ WALLET SERVICE │
 │     :8084      │       │     :8081      │       │     :8082      │
 └───────┬────────┘       └───────┬────────┘       └───────┬────────┘
         │                        │                        │
         ▼                        ▼                        ▼
    PostgreSQL              PostgreSQL              PostgreSQL

                              ┌─────────────────────┐
                              │ TRANSACTION SERVICE │
                              │        :8083        │
                              └──────────┬──────────┘
                                         │
                                         ▼
                                    PostgreSQL
```

---

## Microservices

| Component | Port | Responsibility |
|---|---:|---|
| Eureka Server | `8761` | Service registration and discovery |
| API Gateway | `8080` | Central entry point and request routing |
| User Service | `8081` | User profiles and user information |
| Wallet Service | `8082` | Wallet creation, deposits, withdrawals and balances |
| Transaction Service | `8083` | Transfers, transaction records and transaction status |
| Auth Service | `8084` | Registration, login and authentication |

---

## Technology Stack

### Backend

- Java
- Spring Boot
- Spring Data JPA
- Spring Security
- REST APIs
- Maven

### Microservices & Infrastructure

- Spring Cloud
- Eureka Service Discovery
- API Gateway

### Security

- JWT Authentication
- BCrypt Password Hashing
- Bearer Token Authentication

### Database

- PostgreSQL

### Development & Testing

- IntelliJ IDEA
- REST Client
- Git
- GitHub

---

## Core Features

### Authentication

The Auth Service provides:

- User registration
- User login
- Password verification
- JWT generation
- BCrypt password hashing

### User Management

The User Service provides:

- User information
- User profile access
- Protected user APIs

### Wallet Management

The Wallet Service provides:

- Wallet creation
- Deposits
- Withdrawals
- Balance retrieval
- Balance updates

### Transaction Management

The Transaction Service provides:

- Money transfers
- Transaction creation
- Transaction references
- Transaction status management
- Transaction history
- Successful transaction processing
- Failed transaction recording
- Failure compensation

---

## Authentication Flow

```text
User
 │
 ▼
Login Request
 │
 ▼
Auth Service
 │
 ▼
JWT Token
 │
 ▼
Authorization: Bearer <JWT>
 │
 ▼
API Gateway
 │
 ▼
Protected Service
```

Protected APIs require a valid JWT.

```text
Request without JWT
        │
        ▼
401 Unauthorized


Request with valid JWT
        │
        ▼
200 OK
```

Passwords are protected using BCrypt rather than storing plaintext passwords.

---

## API Gateway

The API Gateway provides a centralized entry point for backend APIs.

```text
Client
  │
  ▼
API Gateway :8080
  │
  ├── /api/auth/**          → Auth Service
  │
  ├── /api/users/**         → User Service
  │
  ├── /api/wallet/**        → Wallet Service
  │
  └── /api/transactions/**  → Transaction Service
```

The gateway provides a unified client-facing entry point while keeping individual microservices independently deployable.

---

## Eureka Service Discovery

PayVault uses Eureka for service registration and discovery.

```text
                         ┌─────────────────┐
                         │ Eureka Server   │
                         │     :8761       │
                         └────────┬────────┘
                                  │
             ┌────────────────────┼────────────────────┐
             │                    │                    │
             ▼                    ▼                    ▼
       Auth Service         User Service        Wallet Service
                                                       
                                  │
                                  ▼
                         Transaction Service
```

Services register with Eureka, allowing the distributed backend to discover registered services.

---

## Wallet Workflow

```text
Authenticated Request
        │
        ▼
    API Gateway
        │
        ▼
   Wallet Service
        │
        ├── Create Wallet
        │
        ├── Deposit
        │
        ├── Withdraw
        │
        └── Retrieve Balance
        │
        ▼
    PostgreSQL
```

The Wallet Service is responsible for maintaining wallet state and balance information.

---

## Transaction Workflow

A successful transfer follows the following logical flow:

```text
Client
  │
  ▼
API Gateway
  │
  ▼
Transaction Service
  │
  ├── Validate Transfer
  │
  ├── Debit Sender
  │
  ├── Credit Receiver
  │
  ├── Create Transaction Record
  │
  ▼
COMPLETED
```

Each transaction maintains important information including:

- Transaction ID
- Sender ID
- Receiver ID
- Amount
- Timestamp
- Transaction reference
- Transaction status
- Optional transaction note

---

## Transaction Traceability

Transactions can be retrieved using their transaction ID or unique transaction reference.

Example:

```http
GET /api/transactions/{id}
```

Example transaction structure:

```json
{
  "id": 14,
  "amount": 200,
  "senderUserId": 11,
  "receiverUserId": 12,
  "status": "COMPLETED",
  "transactionReference": "TXN-..."
}
```

Transaction traceability allows completed and failed operations to be independently verified after execution.

---

## Fault Tolerance & Compensation

A key objective of PayVault is to prevent inconsistent wallet balances when a transaction fails during processing.

The system includes controlled failure simulation to validate its recovery behavior.

```text
Transfer Request
      │
      ▼
Debit Sender
      │
      ▼
Receiver Operation
      │
      ▼
    FAILURE
      │
      ▼
 Compensation
      │
      ▼
Restore Previous State
      │
      ▼
Transaction = FAILED
```

During the validated failure scenario:

```text
Transfer Attempt       → ₹100
Receiver Operation     → Failed
Compensation           → Executed
Sender Balance         → Restored
Receiver Balance       → Unchanged
Transaction Status     → FAILED
```

The failed operation is also recorded as a transaction with a `FAILED` status, providing traceability for unsuccessful transfers.

---

## Database Architecture

PayVault follows a database-per-service approach using PostgreSQL.

```text
Auth Service
     │
     ▼
PostgreSQL


User Service
     │
     ▼
PostgreSQL


Wallet Service
     │
     ▼
PostgreSQL


Transaction Service
     │
     ▼
PostgreSQL
```

Each service maintains ownership of its respective data, reducing direct coupling between services.

---

## API Endpoints

### Auth Service

```http
GET  /api/auth/test
POST /api/auth/signup
POST /api/auth/login
```

### User Service

```http
GET /api/users/test
GET /api/users/profile
GET /api/users/{id}
```

### Wallet Service

```http
GET  /api/wallet/test
POST /api/wallet/create/{userId}
GET  /api/wallet/user/{userId}
PUT  /api/wallet/deposit/{userId}?amount={amount}
PUT  /api/wallet/withdraw/{userId}?amount={amount}
```

### Transaction Service

```http
GET  /api/transactions/test
POST /api/transactions/create
POST /api/transactions/transfer
GET  /api/transactions/{id}
GET  /api/transactions/reference/{reference}
GET  /api/transactions/sent/{userId}
GET  /api/transactions/received/{userId}
GET  /api/transactions/status/{status}
PUT  /api/transactions/{id}/status
```

---

## Example Transfer Request

```http
POST /api/transactions/transfer?senderUserId=11&receiverUserId=12&amount=200
Authorization: Bearer <JWT>
```

A successful response contains the transaction ID, amount, sender, receiver, timestamp, status, and transaction reference.

Example:

```json
{
  "amount": 200,
  "id": 14,
  "receiverUserId": 12,
  "senderUserId": 11,
  "status": "COMPLETED",
  "transactionReference": "TXN-..."
}
```

---

## Design Thinking Foundation

PayVault was developed using a Design Thinking approach to translate user needs into backend system requirements.

```text
EMPATHIZE
    ↓
Understand user needs and concerns
    ↓
DEFINE
    ↓
Identify security, reliability and traceability requirements
    ↓
IDEATE
    ↓
Design the microservice solution
    ↓
PROTOTYPE
    ↓
Implement the backend architecture
    ↓
TEST
    ↓
Validate successful and failed transaction scenarios
```

### User Need → Technical Response

| User Need | Technical Response |
|---|---|
| Secure access | JWT authentication |
| Password protection | BCrypt hashing |
| Clear transaction status | Transaction status management |
| Accurate balance | Wallet Service |
| Transaction traceability | Transaction ID and reference |
| Reliable money transfer | Transaction workflow |
| Failure recovery | Compensation mechanism |
| Service scalability | Microservice architecture |

---

## Testing & Validation

The backend was validated through API-level testing.

### Authentication

- User registration
- User login
- JWT generation
- Protected API without JWT → `401 Unauthorized`
- Protected API with valid JWT → `200 OK`

### Wallet Operations

- Wallet creation
- Deposit
- Withdrawal
- Balance verification
- Balance update

### Transaction Operations

- Successful money transfer
- Transaction creation
- Transaction lookup
- Transaction reference lookup
- Sent transaction history
- Received transaction history
- Transaction status verification
- Controlled receiver failure
- Compensation verification
- Failed transaction recording

---

## Project Structure

```text
PayVault/
│
├── backend/
│   │
│   ├── api-gateway/
│   │   ├── src/
│   │   └── pom.xml
│   │
│   ├── auth-service/
│   │   ├── src/
│   │   └── pom.xml
│   │
│   ├── eureka-server/
│   │   ├── src/
│   │   └── pom.xml
│   │
│   ├── transaction-service/
│   │   ├── src/
│   │   └── pom.xml
│   │
│   ├── user-service/
│   │   ├── src/
│   │   └── pom.xml
│   │
│   └── wallet-service/
│       ├── src/
│       └── pom.xml
│
└── README.md
```

---

## Getting Started

### Prerequisites

Make sure the following are installed:

- Java
- Maven
- PostgreSQL
- Git

### Clone the Repository

```bash
git clone https://github.com/KoritalaBhavana/PayVault.git
cd PayVault
```

### Start the Backend Services

Start the services in the following order:

```text
1. Eureka Server
2. Auth Service
3. User Service
4. Wallet Service
5. Transaction Service
6. API Gateway
```

### Service URLs

Eureka Dashboard:

```text
http://localhost:8761
```

API Gateway:

```text
http://localhost:8080
```

---

## Repository Status

### Backend

- [x] Spring Boot Microservices
- [x] Eureka Service Discovery
- [x] API Gateway
- [x] Auth Service
- [x] User Service
- [x] Wallet Service
- [x] Transaction Service
- [x] JWT Authentication
- [x] BCrypt Password Protection
- [x] PostgreSQL Persistence
- [x] Wallet Operations
- [x] Transaction Processing
- [x] Transaction Traceability
- [x] Failure Simulation
- [x] Compensation Handling
- [x] API Testing
- [x] Backend pushed to GitHub

### Upcoming

- [ ] Frontend integration
- [ ] End-to-end frontend/backend testing
- [ ] Deployment
- [ ] Additional automated testing

---

## Security Note

Sensitive credentials such as database passwords, JWT secrets, access tokens, and other private configuration values should not be exposed in public repositories.

For production deployments, sensitive configuration should be supplied using environment variables or a dedicated secrets-management solution.

---

## Team

**Team Name:** PS20-S-06-02

| Team Member | Primary Contribution |
|---|---|
| **Bhavana Koritala** | Backend architecture and development, Spring Boot microservices, JWT authentication, API Gateway integration, transaction workflow, fault-tolerance implementation, API testing and system integration |
| **Sahithi** | Requirement analysis, Design Thinking documentation, API testing, database verification, documentation and presentation support |
| **Afridi** | System research, architecture documentation, testing support, presentation preparation and project documentation |

---

## Project Objective

PayVault demonstrates the design and implementation of a secure, traceable, and fault-tolerant digital wallet backend using distributed microservices.

The system combines authentication, user management, wallet operations, transaction processing, service discovery, centralized routing, persistent storage, transaction traceability, and failure recovery into a unified backend architecture.

---

## Built With

```text
Java
Spring Boot
Spring Cloud
Spring Security
Microservices
API Gateway
Eureka
JWT
BCrypt
PostgreSQL
Spring Data JPA
REST APIs
Maven
Git
GitHub
```

---

## License

This project is developed for academic and educational purposes.

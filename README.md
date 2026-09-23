# PayVault

## Fault-Tolerant Digital Wallet & Real-Time Financial Ledger System

PayVault is a backend-focused digital wallet platform designed to provide secure money movement, real-time wallet balance management, transaction traceability, and controlled failure recovery.

The system is implemented using a **Spring Boot microservices architecture**, with **Eureka Service Discovery**, **API Gateway**, **JWT-based authentication**, **BCrypt password protection**, and **PostgreSQL persistence**.

The project focuses on an important requirement of financial systems: a transaction should not leave the system in an inconsistent state when one part of the operation fails.

---

## Project Overview

Digital wallet systems need more than simple money transfer APIs. A reliable financial backend must address:

- Secure user authentication
- Controlled access to protected APIs
- Wallet and balance management
- Reliable money transfers
- Transaction traceability
- Clear transaction states
- Failure handling and compensation
- Service discovery and centralized routing
- Persistent financial records

PayVault was designed around these requirements and implemented as a collection of independently deployable Spring Boot microservices.

---

## Architecture

```text
                         ┌─────────────────────┐
                         │       Client        │
                         │   REST / API Client │
                         └──────────┬──────────┘
                                    │
                                    ▼
                         ┌─────────────────────┐
                         │     API Gateway     │
                         │       :8080         │
                         └──────────┬──────────┘
                                    │
                         ┌──────────▼──────────┐
                         │   Eureka Server     │
                         │       :8761         │
                         │  Service Discovery  │
                         └──────────┬──────────┘
                                    │
              ┌─────────────────────┼─────────────────────┐
              │                     │                     │
              ▼                     ▼                     ▼
      ┌──────────────┐      ┌──────────────┐      ┌──────────────┐
      │ Auth Service │      │ User Service │      │Wallet Service│
      │    :8084     │      │    :8081     │      │    :8082     │
      └──────┬───────┘      └──────┬───────┘      └──────┬───────┘
             │                     │                     │
             ▼                     ▼                     ▼
        PostgreSQL            PostgreSQL            PostgreSQL

                              ┌──────────────────────┐
                              │ Transaction Service  │
                              │        :8083         │
                              └──────────┬───────────┘
                                         │
                                         ▼
                                    PostgreSQL

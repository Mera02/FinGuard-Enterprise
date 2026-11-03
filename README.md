# FinGuard Enterprise

### Intelligent Fraud Detection & Financial Transaction Monitoring Platform

**Full-Stack Application | Java 21 | Spring Boot | React | TypeScript | PostgreSQL**

FinGuard Enterprise is an enterprise-style financial fraud detection and transaction monitoring platform, developed to demonstrate secure full-stack application engineering, deterministic fraud evaluation, risk scoring, role-based access control, investigation workflows, and auditability.

The system uses **synthetic financial data exclusively** and is intended for educational, technical demonstration, and software engineering portfolio purposes.

**Project Status:** Functional Local MVP — Successfully Built and Tested

**Release:** Local Portfolio Release Candidate

**Public Production Deployment:** Not yet approved

---

## Project Overview

FinGuard Enterprise simulates a financial monitoring environment in which transactions are processed, evaluated against predefined fraud detection rules, assigned risk scores, and monitored through a structured alert and investigation workflow.

The platform combines backend business logic, secure authentication, database integrity, role-based authorization, monitoring dashboards, and automated testing within a modular monolith architecture.

### Key Capabilities

- Secure session-based authentication
- Role-based authorization for three user roles
- User administration and access management
- Synthetic financial transaction management
- Automated, rule-based fraud evaluation
- Deterministic and explainable risk scoring
- Fraud alert generation and management
- Investigation management workflows
- Monitoring dashboards and operational analytics
- Security and administrative audit logging
- PostgreSQL-backed persistence and transactional integrity
- REST API integration between frontend and backend

---

## Technology Stack

| Layer | Technologies |
|---|---|
| Backend | Java 21, Spring Boot 4.1.2 |
| Security | Spring Security, Session Authentication, CSRF Protection, RBAC |
| Frontend | React, TypeScript, Vite, Tailwind CSS |
| Database | PostgreSQL 17 |
| Data Access | Spring JDBC, JdbcClient |
| Build Tools | Maven, npm |
| Testing | JUnit, Spring Boot Integration Tests, Frontend Build and Lint |
| Version Control | Git, GitHub |
| Development Environment | Visual Studio Code, Windows |

---

## System Architecture

FinGuard Enterprise follows a **modular monolith architecture**, with logically separated backend modules and a unified relational database.


```mermaid
flowchart TD
    Browser["Web Browser"]
    Frontend["React and TypeScript Frontend"]
    Security["Spring Security"]
    API["Spring Boot REST API"]
    Services["Business Service Modules"]
    Database[("PostgreSQL 17")]
    Audit["Audit Logging"]

    Browser --> Frontend
    Frontend --> Security
    Security --> API
    API --> Services
    Services --> Database
    Services --> Audit
    Audit --> Database
```


### Architectural Principles

- Modular separation of responsibilities
- Service Layer design pattern
- Dependency Injection
- Repository-based data access where appropriate
- REST-style HTTP/JSON communication
- Backend-enforced authorization
- Transactional database operations
- Consistent auditing of supported business operations

The backend is organized into ten logical modules:

1. Identity and Access Management
2. User Administration
3. Synthetic Dataset Management
4. Transaction Management
5. Fraud Evaluation
6. Risk Scoring
7. Alert Management
8. Investigation Management
9. Monitoring and Analytics
10. Audit Logging

---

## User Roles and Access Control

FinGuard Enterprise implements three approved user roles.

| Role | Primary Responsibility |
|---|---|
| Administrator | User administration, access control, and administrative auditing |
| Fraud Analyst | Transaction review, fraud analysis, alerts, and investigation activities |
| Supervisor | Monitoring, oversight, and authorized investigation workflows |

Authorization is enforced at the backend rather than relying solely on frontend navigation restrictions.

Unauthorized requests are rejected through application security controls.

---

## Fraud Detection and Risk Scoring

FinGuard Enterprise implements a deterministic fraud detection mechanism based on predefined evaluation rules.

Each eligible transaction is assessed against three independent rules.

| Fraud Detection Rule | Maximum Score |
|---|---:|
| High Transaction Amount | 50 |
| Source Transaction Velocity | 30 |
| Off-Hours Transaction Activity | 20 |
| **Total Possible Risk Score** | **100** |

### Risk Classification

| Risk Score | Classification |
|---|---|
| 0–29 | LOW |
| 30–59 | MEDIUM |
| 60–100 | HIGH |

Fraud alerts are generated for qualifying transactions with a risk score of **50 or higher**.

### Evaluation Workflow

1. A synthetic financial transaction becomes eligible for evaluation.
2. The scheduled fraud evaluation workflow identifies pending transactions.
3. Applicable detection rules are executed.
4. Individual rule results are recorded.
5. The final transaction risk score is calculated.
6. Qualifying fraud alerts are created.
7. Evaluation results become available for monitoring and review.

Evaluation processing uses transactional database operations and concurrency controls designed to prevent duplicate evaluations.

Under the approved MVP policy, completed evaluations are not reevaluated.

---

## Security Features

The application implements multiple security controls, including:

- Spring Security authentication and authorization
- Server-managed HTTP sessions
- CSRF protection for state-changing requests
- Role-based API access restrictions
- HTTP-only session cookie configuration
- Configurable secure cookie settings
- Restricted administrative endpoints
- Authorization regression testing
- Structured audit logging

### Security Considerations

The current release has been verified in a local development environment.

Before public production deployment, additional security hardening is required, including review of development authentication configuration, final verification of authorization-denial auditing, secure release configuration, HTTPS deployment, and credential management.

**This project is not presented as a production-certified financial system.**

---

## Database Design

FinGuard Enterprise uses PostgreSQL as its relational database.

The approved database schema contains **9 core tables** supporting:

- Identity and access management
- Synthetic transactions
- Fraud evaluations
- Individual fraud rule results
- Fraud alerts
- Investigations
- Audit history

Database initialization is managed through versioned SQL migration scripts.

The implementation includes integrity constraints, indexing, and transactional consistency checks.

---

## Testing and Quality Assurance

Testing was a core part of the implementation process.

### Verified Test Results

| Verification Area | Recorded Result |
|---|---|
| Full Backend Regression Baseline | 253 / 253 PASS |
| Targeted Database Integration Regression | 24 / 24 PASS |
| Targeted Security Regression | 27 / 27 PASS |
| Database Integrity Checks | 11 / 11 PASS |
| Local API Benchmark Requests | 60 / 60 HTTP 200 |
| Frontend Production Build | PASS |
| Frontend Lint | PASS |
| PostgreSQL Backup Restoration | PASS |
| Standalone Spring Boot JAR Startup | PASS |
| Local Frontend–Backend Integration | PASS |

These results represent recorded verification runs at different development checkpoints and should not be interpreted as one combined final test execution.

The project also maintains a requirements-based test catalogue with **98 planned test cases**, along with coverage reconciliation and outstanding verification items.

### Quality Assurance Focus

- Functional testing
- Backend integration testing
- Authentication and authorization testing
- Fraud evaluation correctness
- Duplicate prevention and concurrency behavior
- Database integrity
- Audit history verification
- Local performance measurement
- Backup and recovery verification
- Release smoke testing

Test reports and implementation evidence are maintained in the `docs/qa/` directory.

---

## Repository Structure

```text
FinGuard-Enterprise/
|
|-- backend/
|   |-- src/
|   |   |-- main/
|   |   |-- test/
|   |-- pom.xml
|
|-- frontend/
|   |-- src/
|   |-- package.json
|
|-- docs/
|   |-- qa/
|   |-- IMPLEMENTATION_PROGRESS.md
|
|-- scripts/
|
|-- .gitignore
|-- README.md
```

**Directory responsibilities:**

- `backend/` — Spring Boot application, security, business logic, persistence, and tests
- `frontend/` — React application, interface components, pages, and API integration
- `docs/` — Project documentation, implementation progress, and QA evidence
- `scripts/` — Supporting development and verification scripts

---

## Local Development and Execution

The following setup describes the verified Windows development environment.

### Prerequisites

- Java Development Kit 21
- Node.js and npm
- PostgreSQL 17
- Git
- Maven Wrapper (included with the backend)

### 1. Clone the Repository

```bash
git clone https://github.com/Mera02/FinGuard-Enterprise.git
cd FinGuard-Enterprise
```

Repository access is required while the project remains private.

### 2. Configure the Database

Prepare a local PostgreSQL database and execute the approved SQL schema migration scripts.

The verified development environment uses:

- Database: `finguard_dev`
- PostgreSQL port: `5433`
- Application schema: `finguard`

Review the configuration examples in:

- `backend/.env.example`
- `frontend/.env.example`

Configure required environment variables and database credentials locally.

**Never commit actual passwords, access tokens, private keys, or local `.env` files.**

### 3. Build the Backend

From the project root:

```powershell
cd backend
.\mvnw.cmd clean package
```

### 4. Start the Backend

```powershell
java -jar target\backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

The verified local backend runs on:

`http://localhost:8080`

Health endpoint:

`GET http://localhost:8080/api/v1/health`

The development profile is intended for controlled local testing only.

### 5. Build the Frontend

Open another terminal:

```powershell
cd frontend
npm.cmd install
npm.cmd run build
```

### 6. Start the Frontend Production Preview

```powershell
npm.cmd run preview -- --host 127.0.0.1 --port 4173
```

Open:

`http://127.0.0.1:4173`

The Vite production preview has been verified against the local backend.

**Note:** This is a local production-build preview, not a public production deployment.

---

## Project Development Process

Development followed an approved specification and implementation roadmap, with an emphasis on traceability and verification.

The process included:

1. Requirements and architectural analysis
2. Development environment preparation
3. Backend and frontend project initialization
4. PostgreSQL database schema implementation
5. Authentication and role-based authorization
6. Transaction and fraud detection modules
7. Alert and investigation workflows
8. Monitoring and analytics functionality
9. Audit logging and security verification
10. Integration testing and regression testing
11. Database integrity and backup verification
12. Local release packaging and smoke testing

Implementation progress and verification artifacts are maintained in the repository documentation.

---

## Current Project Status

**Functional Local MVP — Implemented and Verified**

Completed and demonstrated capabilities include:

- Backend and frontend application integration
- PostgreSQL connectivity
- Role-based authentication and tested access restrictions
- Synthetic transaction management
- Automated fraud evaluation
- Deterministic risk scoring
- Alert and investigation modules
- Monitoring dashboards
- Administrative functionality
- Audit history functionality
- Automated backend tests
- Database backup and restoration
- Standalone backend JAR execution
- Frontend production build and local preview

### Known Limitations

The following items remain outside the verified local release scope or require additional work:

- Public HTTPS production deployment
- Final production authentication hardening
- Final verification of authorization-denial auditing
- Full-scale load and performance testing
- Formal accessibility verification
- Remaining release security and configuration checks

These limitations are documented to distinguish a functional portfolio MVP from a production-ready financial application.

---

## Future Improvements

Potential future development areas include:

- Production-grade HTTPS deployment
- Expanded monitoring and alerting
- More extensive performance and load testing
- Accessibility improvements
- Enhanced operational observability
- Expanded fraud detection strategies
- Additional deployment automation

These are future enhancements and are not claimed as implemented functionality.

---

## Documentation

Additional technical and verification documentation is available in the repository:

- `docs/IMPLEMENTATION_PROGRESS.md`
- `docs/qa/`
- Approved project specification and implementation roadmap
- Database migration scripts
- Backend automated test suites

---

## Purpose and Disclaimer

FinGuard Enterprise is an educational and portfolio-oriented software engineering project.

The platform uses synthetic financial information and does not connect to real banking infrastructure, process actual payments, or make live financial decisions.

Its purpose is to demonstrate full-stack engineering, secure application design, fraud detection logic, database management, software testing, and structured software delivery.

---

**FinGuard Enterprise — From Architecture and Requirements to a Functional, Tested Full-Stack MVP.**
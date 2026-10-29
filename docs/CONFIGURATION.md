# FinGuard Enterprise — Configuration Guide

## 1. Purpose

This document defines the local environment configuration conventions for FinGuard Enterprise.

The application consists of a Spring Boot backend and a React/TypeScript/Vite frontend.

Configuration must remain reproducible, safe, and consistent with the approved Project Specification and P00 Development Handoff Summary.

## 2. Backend Configuration

**Location:** `backend/src/main/resources/application.properties`

The initial configuration is:

```properties
spring.application.name=finguard-enterprise
server.port=${FINGUARD_SERVER_PORT:8080}
logging.level.root=${FINGUARD_LOG_LEVEL:INFO}
```

### Supported Environment Variables

| Variable | Default | Description |
|---|---|---|
| FINGUARD_SERVER_PORT | 8080 | Spring Boot HTTP server port |
| FINGUARD_LOG_LEVEL | INFO | Root logging level |

Spring Boot reads these values from the operating system environment. It does not automatically load `backend/.env.example` or `backend/.env`.

The example file documents the supported variables without storing credentials.

## 3. Frontend Configuration

**Location:** `frontend/.env.example`

```dotenv
VITE_APP_NAME=FinGuard Enterprise
VITE_API_BASE_URL=http://localhost:8080
```

| Variable | Purpose |
|---|---|
| VITE_APP_NAME | Public application display name |
| VITE_API_BASE_URL | Intended local backend API base URL |

These values are configuration examples.

The frontend currently displays a development foundation page. API integration has not been implemented.

Vite exposes `VITE_`-prefixed environment variables to frontend application code. Never place passwords, tokens, private keys, or database credentials in these variables.

## 4. Local Environment Conventions

- Commit `.env.example` files as safe configuration templates.
- Keep actual local `.env` and `.env.local` files outside Git.
- Do not store credentials in source code.
- Do not commit passwords, secrets, personal access tokens, or private keys.
- Use separate configuration scopes for the backend and frontend.
- Do not introduce new infrastructure or external integrations without approval.

An example file does not automatically activate its values.

## 5. Local Startup

### Backend

From the `backend` directory:

```cmd
mvnw.cmd spring-boot:run
```

Default URL: `http://localhost:8080`

Example of a temporary port override in CMD:

```cmd
set "FINGUARD_SERVER_PORT=8081"
mvnw.cmd spring-boot:run
```

### Frontend

From the `frontend` directory:

```cmd
npm.cmd run dev
```

Default development URL: `http://localhost:5173`

Backend and frontend are independently startable.

## 6. Build Verification

### Backend

```cmd
mvnw.cmd -DskipTests package
```

### Frontend

```cmd
npm.cmd run build
npm.cmd run lint
```

These commands validate build and lint behavior. They do not constitute execution of the complete planned software test catalogue.

## 7. Database Configuration Status

- Approved database technology: PostgreSQL 17
- Local PostgreSQL 17 service: available on port 5433
- FinGuard application database: not initialized
- Database migrations: not executed
- Application datasource integration: not configured

Database schema implementation remains assigned to P02.

No database credentials should be introduced during TASK-010.

## 8. Security and Scope

TASK-010 establishes safe configuration conventions and verifies the application foundation.

The following are outside its scope:

- Authentication and authorization workflows
- Fraud detection and risk scoring
- Transaction management
- Database schema migrations
- Production deployment
- External banking integrations

## 9. Verification Criteria

TASK-010 can be completed when:

1. Backend configuration uses documented environment variable defaults.
2. Backend and frontend example configuration files exist.
3. No real secrets are tracked in Git.
4. Backend and frontend builds succeed.
5. Frontend lint succeeds.
6. Environment configuration is documented.
7. Configuration override behavior is verified.

## 10. Next Roadmap Step

Following TASK-010 completion and final P01 milestone verification, development proceeds to P02, beginning with TASK-011, according to the approved roadmap.

---

**Document Status:** TASK-010 Configuration Documentation — Pending Final Verification
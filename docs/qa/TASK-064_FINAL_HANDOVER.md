
# FinGuard Enterprise — Final MVP Handover

Date: 2026-11-03
Version: 0.0.1-SNAPSHOT
Project: FinGuard Enterprise

## 1. Project Overview

FinGuard Enterprise is an educational fintech
fraud detection and transaction monitoring system.

The application operates with synthetic
financial information only.

## 2. Technology Stack

Backend:
- Java 21
- Spring Boot 4.1.2
- Spring Security
- JDBC
- Maven

Frontend:
- React
- TypeScript
- Vite
- Tailwind CSS

Database:
- PostgreSQL 17

Architecture:
- Modular monolith
- REST APIs
- Server-managed session authentication
- Role-based authorization

## 3. Implemented Modules

1. Identity and Access Management
2. User Administration
3. Synthetic Dataset Management
4. Transaction Management
5. Fraud Evaluation
6. Risk Scoring
7. Fraud Alert Management
8. Investigation Management
9. Monitoring and Analytics
10. Audit Logging

## 4. Approved User Roles

- ADMINISTRATOR
- FRAUD_ANALYST
- SUPERVISOR

Role restrictions are implemented in backend
security configuration and business services.

## 5. Fraud Detection

The system implements three deterministic rules:

- HIGH_AMOUNT_BAM: 50 points
- SOURCE_VELOCITY_60M: 30 points
- OFF_HOURS_UTC: 20 points

Risk score range: 0 to 100.

Risk categories:
- LOW
- MEDIUM
- HIGH

Qualifying scores generate fraud alerts.

An internal scheduled scanner processes eligible
synthetic transactions.

Completed evaluations cannot be reevaluated
under the approved initial MVP policy.

## 6. Local Development Verification

Successfully verified:

- Backend application startup
- Frontend production preview
- PostgreSQL integration
- Authentication and tested role restrictions
- Fraud evaluation processing
- Risk scoring
- Persistence integrity
- Database backup and restoration
- Automated unit and integration tests

## 7. Quality Evidence

- 253 passing baseline regression tests
- 24 passing targeted database tests
- 27 passing targeted security tests
- 11 passing database integrity checks
- Successful backup restoration
- Successful local API latency measurements

The evidence reflects separate test executions.
A final consolidated regression after all
subsequent changes is not recorded.

## 8. Known Limitations and Open Findings

- Production HTTPS deployment not completed.
- Final release profile not exercised.
- Spring Boot generated development security
  password requires configuration review.
- Service-level authorization denial auditing
  requires final verification and remediation.
- Full performance workload remains unverified.
- Formal accessibility testing remains incomplete.
- Supervisor release-browser smoke evidence
  has not been recorded.
- Release configuration and credential protection
  require final production validation.

## 9. Local Deployment

Backend:

java -jar backend/target/backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev

Frontend:

cd frontend
npm run preview -- --host 127.0.0.1 --port 4173

The development database and required environment
variables must be configured before startup.

Do not use the development profile for
public production hosting.

## 10. Release Decision

LOCAL PORTFOLIO DEMONSTRATION:
ACCEPTABLE WITH DOCUMENTED LIMITATIONS

PUBLIC PRODUCTION DEPLOYMENT:
NOT APPROVED

Reason:

Production security, complete NFR verification,
and release-environment checks remain outstanding.

## 11. Final Summary

FinGuard Enterprise has a functioning local MVP
covering synthetic transaction management,
deterministic fraud analysis, risk scoring,
alert handling, investigations, monitoring,
administration, and audit logging.

The local MVP is suitable for demonstration,
learning, and portfolio presentation.

Future work should prioritize closing the
documented release blockers before public hosting.

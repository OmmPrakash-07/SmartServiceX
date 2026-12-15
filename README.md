# SmartServiceX

<p align="center"><strong>Smart service request and complaint management across a secure, role-based workflow.</strong></p>

<p align="center">
  <a href="https://github.com/OmmPrakash-07/SmartServiceX/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/OmmPrakash-07/SmartServiceX/actions/workflows/ci.yml/badge.svg?branch=security-hardening"></a>
  <img alt="React" src="https://img.shields.io/badge/React-19-149eca?logo=react&logoColor=white">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-4-6DB33F?logo=springboot&logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white">
</p>

SmartServiceX provides a shared workflow for users to submit service complaints, employees to process assigned work, and administrators to manage assignments and reporting. Feature and test status reflects the verified state in the [Phase 5 report](PHASE_5_REPORT.md) and [integration test report](INTEGRATION_TEST_REPORT.md).

## Problem and solution

Service requests often move between separate intake, triage, assignment, and reporting tools. SmartServiceX connects these steps through a React application and backend services, with PostgreSQL persistence, role-based access, classification, assignment, and complaint status tracking.

## Features

- User registration, JWT login, password reset, self-service profile/contact editing, verified password changes, complaint submission, history, and complaint status actions.
- Rule-based Python classification for complaint category and priority.
- Java API orchestration and ownership checks.
- .NET employee and assignment management, including authenticated employee availability controls, automatic/manual assignment, workload-aware availability, and status changes.
- Admin dashboard for users, complaints, employees, assignments, and PHP-backed reports.
- Internal shared-token authentication for service-to-service endpoints.
- Docker Compose development environment with health checks and database migrations.

The PostgreSQL outbox synchronizes assignment and complaint lifecycle changes with version-checked, idempotent assignment-service commands. Administrator recovery supports an audited manual hold only; it does not repair cross-service state. The distributed crash/concurrency matrix remains incomplete, so Phase 5 is not release-ready. See [recovery details](DISTRIBUTED_RECOVERY.md) and [TASKS.md](TASKS.md).

## Roles

| Role | Current capabilities |
| --- | --- |
| User | Register, sign in, create and view owned complaints, and close or reopen eligible complaints. |
| Employee | View linked assignments, manage availability, and update permitted assignment statuses. The Java API checks the authenticated employee mapping. |
| Admin | View management dashboards and reports, and manually assign or reassign complaints. |

## Architecture

```mermaid
flowchart LR
  Browser[React + Vite]
  Java[Spring Boot API]
  DotNet[ASP.NET Core assignments]
  Python[FastAPI classification]
  PHP[PHP reporting]
  DB[(PostgreSQL)]
  Browser -->|JWT API| Java
  Java -->|shared internal token| DotNet
  Java -->|shared internal token| Python
  Java -->|shared internal token| PHP
  Java --> DB
Java -. transactional outbox and recovery worker .-> DB
  DotNet --> DB
  PHP --> DB
```

```mermaid
stateDiagram-v2
  [*] --> OPEN: user submits
  OPEN --> ASSIGNED: employee selected
  ASSIGNED --> IN_PROGRESS: employee accepts
  IN_PROGRESS --> RESOLVED: employee resolves
  RESOLVED --> CLOSED: owner confirms
  CLOSED --> IN_PROGRESS: owner reopens
  ASSIGNED --> ASSIGNED: admin reassigns
```

## Technology stack

| Area | Technology |
| --- | --- |
| Frontend | React 19, Vite, Tailwind CSS |
| Core API | Java 21, Spring Boot, Spring Security, JWT, Flyway |
| Assignment API | ASP.NET Core, Entity Framework Core |
| Classification | Python 3.12, FastAPI |
| Reporting | PHP 8.4 |
| Persistence | PostgreSQL 16 |
| Development and CI | Docker Compose, GitHub Actions, Playwright |

## Repository layout

```text
backend/          Java API and Flyway migrations
dotnet-service/   ASP.NET Core assignment service and EF migrations
frontend/         React application and Playwright specs
python-service/   FastAPI classification service and pytest suite
php-reporting/    PHP reporting endpoints
database/         schema notes and read-only preflight SQL
.github/          GitHub Actions workflows
```

## Prerequisites

- Docker Engine and Docker Compose v2.
- Git.
- For running components outside Docker: Java 21 and Maven, .NET SDK, Node.js/npm, Python and PHP.

## Quick start with Docker Compose

1. Clone the repository and enter its directory.
2. Create a local environment file:

   ```sh
   cp .env.example .env
   ```

3. Replace `POSTGRES_PASSWORD`, `JWT_SECRET` (at least 32 random bytes), and `INTERNAL_SERVICE_TOKEN` with unique local development values. Keep `.env` private; it is ignored by Git.
4. Start the stack:

   ```sh
   docker compose up --build --wait
   ```

5. Open the frontend at `http://localhost:5173`. The Java API is at `http://localhost:8080`; its health endpoint is `/actuator/health`.

To stop the stack without deleting the PostgreSQL data volume, run `docker compose down`. Do not use `down --volumes` if you need to preserve local data. Compose enables .NET migrations for the development environment and configures Flyway baseline version 0 for the shared schema. Review [database migration guidance](DATABASE_MIGRATION_REPORT.md) before using another database.

## Manual local setup

Start PostgreSQL and provide connection strings and non-production secrets through environment variables. Then start each service from its directory:

```sh
# Java API
cd backend && mvn spring-boot:run

# Frontend (in another terminal)
cd frontend && npm ci && npm run dev

# Assignment service
cd dotnet-service && dotnet run

# Python classification service
cd python-service && python -m venv .venv
# Activate .venv, install requirements.txt, then run the app command in LOCAL_SETUP.md
```

PHP reporting requires PHP with PostgreSQL PDO support and an Apache/PHP server configuration. Use [LOCAL_SETUP.md](LOCAL_SETUP.md) for service-specific environment settings and migration safety. Do not point development commands at production databases.

## Environment variables

The root `.env.example` lists Compose variables. Java also requires `JWT_SECRET`; services require the same `INTERNAL_SERVICE_TOKEN`. Optional password-reset email variables are `RESEND_API_KEY` and `MAIL_FROM`. The frontend build accepts `VITE_API_BASE_URL`. Never place production credentials in local files, CI logs, or source control.

## Services and ports

| Service | Local URL | Exposure |
| --- | --- | --- |
| React frontend | `http://localhost:5173` | Host published |
| Java API | `http://localhost:8080` | Host published |
| PostgreSQL | Internal Compose network | Not host published by default |
| ASP.NET Core, FastAPI, PHP | Internal Compose network | Not host published by default |

## API overview

The frontend calls the Java API under `/api`. Main routes include `POST /api/users`, `POST /api/users/login`, `POST /api/auth/forgot-password`, `POST /api/auth/reset-password`, `/api/complaints`, and `/api/assignments`. Admin report data is proxied through `GET /api/assignments/reports`. The Python classifier exposes `POST /api/classify`; internal .NET and PHP endpoints require the internal token. See service controllers and [test cases](test-cases/TEST_CASES.md) for current request contracts.

## Tests and validation

```sh
cd frontend && npm ci && npm run lint && npm run build
cd ../backend && mvn test
cd ../dotnet-service && dotnet test dotnet-service.Tests/dotnet-service.Tests.csproj
cd ../python-service && pytest
docker compose config --quiet
```

PHP files can be checked with `php -l <file>`. Browser tests are in `frontend/e2e`; they require installed Playwright browsers. The current browser suite is limited and does not yet cover the full role workflows. Read [E2E test report](E2E_TEST_REPORT.md) for actual results and blockers.

## Security

The Java API uses JWT authentication, database-backed role checks, resource ownership rules, password hashing, and rate limits. Internal service endpoints require a shared token. Local development secrets are supplied out of band. Shared-token rotation, TLS/private networking, and distributed rate limiting remain production deployment responsibilities. Review [security audit](SECURITY_AUDIT.md) before deployment.

## CI/CD

GitHub Actions runs frontend lint/build, Java tests, .NET build/tests, Python tests, PHP syntax checks, Docker Compose validation, and a protected-route browser smoke test. CI does not deploy to production. Workflow status: [Actions](https://github.com/OmmPrakash-07/SmartServiceX/actions).

## Documentation

- [Local setup](LOCAL_SETUP.md)
- [Development checklist](TASKS.md)
- [Project audit](PROJECT_AUDIT.md)
- [Integration test report](INTEGRATION_TEST_REPORT.md)
- [Database migration report](DATABASE_MIGRATION_REPORT.md)
- [Production deployment configuration](PRODUCTION_DEPLOYMENT.md)
- [Phase 4 report](PHASE_4_REPORT.md)

## Contributing

Create a focused branch, preserve the existing service boundaries, add regression tests for behavior changes, run the relevant checks, and document unverified behavior. Do not commit environment files or credentials. See [AGENTS.md](AGENTS.md) for repository workflow rules.

## License

No license file is present in this repository. All rights remain with the copyright holder unless a license is added.

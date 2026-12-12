# Local development setup

This guide uses local-only values and a separately named Compose project. Never copy production database credentials into local configuration.

## Prerequisites

- Docker Desktop with its Linux container engine running (Compose v2)
- Git
- Node.js 22+ and npm for frontend-only development
- Java 21 and Maven 3.9+ for backend development outside containers
- .NET SDK 10 for the assignment service outside containers
- Python 3.12+ for the classifier outside containers
- PHP 8.3+ with PostgreSQL extensions only when running PHP outside containers
- PostgreSQL client tools for read-only database inspection

Docker Compose builds the frontend, Java API, .NET assignment service, Python classifier, PHP reporting service, and PostgreSQL. Keep internal services and the database on the Compose network; the frontend and Java API are published to the host.

## Configure local values

From the repository root in PowerShell:

```powershell
Copy-Item .env.example .env
```

Edit `.env` and replace `POSTGRES_PASSWORD`, `JWT_SECRET`, and `INTERNAL_SERVICE_TOKEN` with unique random values used only for local development. Do not commit `.env`. The safe placeholders in `.env.example` are not usable credentials.

The frontend defaults to the local Java API. Use `frontend/.env.example` as the reference for optional Vite overrides; do not put internal service tokens or database values in `VITE_*` variables.

## Start the disposable stack

Choose a unique Compose project name so its database volume is separate from other Compose projects:

```powershell
docker compose -p smartservicex-dev up --build --wait
docker compose -p smartservicex-dev ps
```

Open the UI at `http://localhost:5173`; check Java at `http://localhost:8080/actuator/health`. The Compose .NET service uses `Development` and applies EF migrations at startup; this behavior is disabled in production. The local database is disposable development state. `docker compose -p smartservicex-dev down` stops containers and preserves the project volume. Do not remove volumes unless you have confirmed they contain only disposable local test data.

Run the frontend separately:

```powershell
Set-Location frontend
npm ci
npm run dev
```

Use the application UI to register an ordinary USER account. Privileged account and employee provisioning is an administrative setup operation; public registration cannot create ADMIN or EMPLOYEE roles.

## Run checks

```powershell
Set-Location backend
mvn test
Set-Location ..\dotnet-service
dotnet build dotnet-service.csproj
Set-Location ..\python-service
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
pytest
Set-Location ..\frontend
npm ci
npm run lint
npm run build
```

The repository does not yet provide seeded privileged users or a complete automated end-to-end fixture. Do not point these checks at a production database. Migration validation and test data provisioning should use the named disposable database only. The project Compose stack exposes only the Java API and frontend; use `docker compose exec` for internal service inspection.

## Database migration checks

- A new Java database applies versioned Flyway migrations on startup, then Hibernate validates the mapping.
- For a legacy Java database, back it up and compare it using `database/check_java_schema.sql` before an operator-reviewed Flyway baseline. Never replay V1 against an existing installation.
- Apply .NET EF migrations explicitly using the EF tooling after checking migration state. Before the assignment unique index migration, run `database/check_duplicate_assignment_complaint_ids.sql`; the query is read-only and should return zero rows.
- Production migrations require a separate reviewed release procedure, verified backup, and tested restore/forward-fix plan. This setup guide does not authorize production operations.

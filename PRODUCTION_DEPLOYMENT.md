# Production deployment configuration

This document describes the required shape of a deployment; no production deployment has been performed or authorized. Validate the target provider's current networking, health-check, secret, and database features before configuring services.

## Service topology

- Publish the React frontend over HTTPS.
- Publish the Java API over HTTPS and allow browser traffic only from the configured frontend origin.
- Keep PostgreSQL private and reachable only by Java, .NET, and PHP services that require it.
- Keep .NET assignment, Python classification, and PHP reporting private to the application network; do not publish them as public APIs.
- Use production database credentials and service tokens that are distinct for every environment. Store them in the hosting provider's secret manager, never in Git or image build arguments.

## Required configuration

| Component | Configuration |
| --- | --- |
| Java API | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET` (at least 32 random bytes), `INTERNAL_SERVICE_TOKEN`, service base URLs, `FRONTEND_URL`, and optional mail settings |
| .NET | `ConnectionStrings__DefaultConnection`, `INTERNAL_SERVICE_TOKEN`, `FRONTEND_URL`, and `ASPNETCORE_ENVIRONMENT=Production` |
| Python | `INTERNAL_SERVICE_TOKEN` |
| PHP | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_SSLMODE=require`, `INTERNAL_SERVICE_TOKEN`, and allowed frontend origin |
| Frontend | `VITE_API_BASE_URL` set at build time to the public HTTPS Java API origin plus `/api` |

Never put database credentials, JWT signing keys, or the shared token in frontend `VITE_*` variables. Rotate secrets by coordinated release and invalidate active JWTs if the signing key changes.

## Migrations and release order

1. Confirm backups and restore readiness; run the duplicate assignment preflight against a read-only production connection.
2. Compare the existing Java schema with Flyway and review its baseline manually. Do not enable Compose's `SPRING_FLYWAY_BASELINE_ON_MIGRATE` defaults without a schema-specific review.
3. Apply the .NET EF migrations as an explicit release step with `ASPNETCORE_ENVIRONMENT=Production`; do not rely on application startup to mutate production schemas.
4. Deploy private internal services, then the Java API, then the frontend. Verify health and authenticated service calls before directing user traffic.
5. Monitor database connectivity, 401/403 rates, assignment failures, retries, mail delivery, and service health. Keep a tested backup/forward-fix recovery plan.

## Security and availability requirements

- Enforce TLS externally and for cross-network private service traffic; restrict ingress and egress to the required callers.
- Use a managed secret store and define token rotation procedures. Current internal authentication is a shared token, not mutual TLS.
- Put login/reset rate limiting at a shared edge or distributed limiter before scaling Java horizontally; current Java throttles are per-process memory.
- Configure database connection limits, backups, monitoring, and least-privilege accounts. PHP reports need read-only database permissions where practical.
- Add an operational retry/reconciliation mechanism for cross-service complaint and assignment changes before relying on unattended recovery; the current workflow has no durable outbox.

## Readiness and URLs

Use the service health routes `/actuator/health` (Java), `/health` (.NET, Python, PHP), and `/health` (frontend container). Do not expose internal health or API ports publicly unless the hosting design requires it and access is restricted. Public hostnames, TLS certificates, provider IDs, and deployment-specific ports must be supplied by the operator; none are embedded here.

# Skill Finder

Skill Finder is an MVP career-search workspace for resume-based job discovery, explainable skill matching, saved opportunities and application tracking.

## Project layout
- `frontend/`: React 18 + Vite application.
- `backend/`: Java 21 + Spring Boot REST API.
- Backend resume parsing supports PDF and DOCX text extraction.

## Run locally

### Backend
Requires Java 21 and Maven. From `backend/`:

```bash
mvn spring-boot:run
```

The default local database is persistent file-based H2. PostgreSQL is not required for local development.

- API: http://localhost:8080
- H2 console (local only): http://localhost:8080/h2-console
- JDBC URL: `jdbc:h2:file:./data/skillfinder;MODE=PostgreSQL;DB_CLOSE_ON_EXIT=FALSE`
- H2 username: `sa`; password: empty.

### Frontend
From `frontend/`:

```bash
npm install
npm run dev
```

Vite runs at http://localhost:5173 and proxies `/api` requests to the backend.

For a separately hosted backend, set `VITE_API_BASE_URL` to the API base URL before building the frontend (for example, `https://api.example.com/api`).

## Authentication and persistence

- Register: `POST /api/auth/register` with `{ "email": "...", "password": "minimum 8 characters" }`.
- Login: `POST /api/auth/login` with email and password.
- Both return a short-lived JWT. Send it as `Authorization: Bearer <token>` for private endpoints.
- Passwords are stored as BCrypt hashes, never as plain text.
- Resume profile, saved jobs and application records are stored in database tables and scoped to the authenticated user.
- Public endpoint: `GET /api/jobs`.
- Private endpoints include `/api/profile`, `/api/resumes/*`, `/api/saved-jobs`, `/api/applications`, and `/api/jobs/matches`.

The browser stores the JWT in localStorage in this MVP. For a hardened production deployment, consider a secure HttpOnly cookie-based session, refresh-token rotation, rate limiting, email verification, password reset, audit logging and a security review.

## PostgreSQL production profile

Set `SPRING_PROFILES_ACTIVE=postgres` and configure these server environment variables:
- `DB_URL`: PostgreSQL JDBC URL, such as `jdbc:postgresql://HOST:5432/skillfinder`
- `DB_USERNAME`: database username
- `DB_PASSWORD`: database password
- `JWT_SECRET`: a randomly generated secret of at least 32 UTF-8 bytes; never commit it to GitHub
- `CORS_ALLOWED_ORIGINS`: exact public frontend origin, e.g. `https://your-site.example`
- `JWT_EXPIRATION_MINUTES`: optional, defaults to 60
- `PORT`: optional, defaults to 8080

Do not use the local development JWT secret in production. The PostgreSQL profile disables the H2 console. Database schema auto-update is currently enabled for the MVP; before production launch, replace it with reviewed Flyway/Liquibase migrations and set Hibernate DDL mode to validate.

## Docker and Railway deployment\n\nThe root `Dockerfile` builds the React frontend and Java 21 backend into one Spring Boot service. The backend serves the React files and API from the same HTTPS origin. See [RAILWAY_DEPLOYMENT.md](RAILWAY_DEPLOYMENT.md) for Railway service setup and environment variables. For local container development, `docker compose up --build` starts the frontend, backend and PostgreSQL services at `http://localhost:8081`.\n\n## Current MVP capabilities and limitations
- Candidate resume upload (PDF/DOCX) or pasted resume text.
- Basic candidate profile extraction and editable profile fields.
- Job discovery with illustrative sample listings, filters and explainable match scores.
- Account-backed resume profile, saved jobs and application tracker.
- Responsive dashboard and career insights.
- Included job listings are illustrative demo data, not live or verified vacancies. Application links lead to employer career pages.
- Resume parsing uses basic text/keyword extraction, not a production-grade AI parser.
- Free/Pro plan screens are previews only; payment processing, live job feeds, email alerts and AI-provider integration are not included.
- JWT is currently stored in browser localStorage. Do not treat this MVP as production-hardened until the remaining security checklist is completed.

## Production checklist
1. Configure PostgreSQL, strong JWT secret and exact CORS origin in the hosting provider.
2. Configure automated PostgreSQL backups and test restore procedures.
3. Add rate limiting, email verification, password reset and token revocation/refresh strategy.
4. Add secure resume storage, retention policy, export and account deletion.
5. Integrate authorized live job feeds with deduplication and expiry.
6. Add observability, CI/CD deployment checks and independent security review.

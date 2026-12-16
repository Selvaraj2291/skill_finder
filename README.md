# Skill Finder

Skill Finder is an MVP career-search workspace for resume-based job discovery, explainable skill matching, saved opportunities and application tracking.

## Project layout
- `frontend/`: React 18 + Vite single-page application.
- `backend/`: Java 21 + Spring Boot REST API.
- `backend/src/main/java/com/skillfinder/service/ResumeParserService.java`: PDF/DOCX text extraction and basic profile parsing.

## Database configuration

### Local development (default)
The backend uses a persistent H2 file database by default. PostgreSQL is **not required** to start the backend locally.

From `backend/` run:
```bash
mvn spring-boot:run
```
H2 console (local development only): http://localhost:8080/h2-console
JDBC URL: `jdbc:h2:file:./data/skillfinder;MODE=PostgreSQL;DB_CLOSE_ON_EXIT=FALSE`
Username: `sa`; password: empty.

### Production
Set `SPRING_PROFILES_ACTIVE=postgres` and configure:
- `DB_URL`: PostgreSQL JDBC URL
- `DB_USERNAME`: database username
- `DB_PASSWORD`: database password
- `PORT`: optional server port (defaults to 8080)

The production profile disables the H2 console and validates the schema rather than automatically changing it.

## Run locally

### Frontend
```bash
cd frontend
npm install
npm run dev
```
Vite runs at http://localhost:5173 and proxies `/api` requests to the backend at http://localhost:8080.

For a separately hosted backend, set `VITE_API_BASE_URL` to its base API URL before building the frontend.

### Backend
Requires Java 21 and Maven. See the database configuration above. API runs at http://localhost:8080.

## Current MVP capabilities
- Candidate resume upload (PDF/DOCX) or pasted resume text.
- Basic candidate profile extraction and editable profile fields.
- Job discovery with illustrative sample listings, filters and explainable match scores.
- Saved jobs and application tracking stored in browser local storage.
- Responsive dashboard and career insights.

## Important limitations
- Included job listings are illustrative demo data, not live or verified vacancies. Application links lead to employer career pages.
- Resume parsing uses basic text/keyword extraction, not a production-grade AI parser.
- The current API stores the latest parsed profile in application memory and is not multi-user.
- No production authentication, user isolation, payment processing, email alerts, live job feeds, or AI-provider integration is included.
- Do not upload real sensitive resumes to a public deployment until authentication, authorization, encrypted persistence, privacy controls, validation, rate limiting and security testing are implemented.
- Free/Pro plan screens are product previews only; no billing or server-side entitlement enforcement exists.

## Production milestones
1. Add authentication and user-scoped persistence.
2. Integrate authorized job feeds/company ATS sources and deduplication/expiry handling.
3. Add robust resume parsing, user consent, export and deletion workflows.
4. Implement secure subscription entitlements and payment provider integration.
5. Add automated tests, observability, CI/CD and production security review.

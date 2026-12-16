# Skill Finder

Skill Finder is an MVP career-search workspace for resume-based job discovery, explainable skill matching, saved opportunities and application tracking.

## Project layout
- `frontend/`: React 18 + Vite single-page application.
- `backend/`: Java 21 + Spring Boot REST API.
- `backend/src/main/java/com/skillfinder/service/ResumeParserService.java`: PDF/DOCX text extraction and basic profile parsing.

## Run locally
### Frontend
```bash
cd frontend
npm install
npm run dev
```
Vite runs at http://localhost:5173.

### Backend
Requires Java 21 and Maven. Configure PostgreSQL using `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`, then:
```bash
cd backend
mvn spring-boot:run
```
API runs at http://localhost:8080.

## MVP capabilities
- Candidate resume upload (PDF/DOCX) or pasted resume text.
- Candidate profile extraction and editable profile fields.
- Job discovery with sample listings, filters and explainable match scores.
- Saved jobs and application tracking stored in browser local storage.
- Responsive dashboard and career insights.

## Important limitations
- The included job listings are illustrative demo data, not live or verified vacancies. Application links lead to employer career pages.
- Resume parsing uses basic text/keyword extraction, not a production-grade AI parser.
- The current API stores the latest parsed profile in application memory and is not multi-user.
- No production authentication, user isolation, payment processing, email alerts, live job feeds, or AI-provider integration is included.
- Do not upload real sensitive resumes to a public deployment until authentication, authorization, encrypted persistence, privacy controls, validation, rate limiting and security testing are implemented.
- Free/Pro plan screens are product previews only; no billing or server-side entitlement enforcement exists.

## Next production milestones
1. Add authentication and user-scoped persistence.
2. Integrate authorized job feeds/company ATS sources and deduplication/expiry handling.
3. Add robust resume parsing, user consent, export and deletion workflows.
4. Implement secure subscription entitlements and payment provider integration.
5. Add automated tests, observability, CI/CD and production security review.

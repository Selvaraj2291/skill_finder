# Railway deployment guide

This repository is prepared for a **single public web service + PostgreSQL** deployment. The root Dockerfile builds React and Spring Boot together; Spring Boot serves the React static files and the API on the same origin.

## 1. Create the Railway project
1. Connect Railway to the GitHub repository `Selvaraj2291/skill_finder`.
2. Create a new project and add a PostgreSQL database.
3. Add a service from the same GitHub repository. Leave the service root directory as `/` so Railway detects the root `Dockerfile`.
4. Wait for the first build to complete. Configure the service health-check path as `/api/health`.

## 2. Configure application variables

Set these variables on the **application service**. Use Railway's variable-reference picker to reference the matching values from the PostgreSQL service (the exact service name in the reference may differ):

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `postgres` |
| `PGHOST` | Reference PostgreSQL `PGHOST` |
| `PGPORT` | Reference PostgreSQL `PGPORT` |
| `PGDATABASE` | Reference PostgreSQL `PGDATABASE` |
| `PGUSER` | Reference PostgreSQL `PGUSER` |
| `PGPASSWORD` | Reference PostgreSQL `PGPASSWORD` |
| `JWT_SECRET` | Generate a new random secret of at least 32 UTF-8 bytes; store only in Railway variables |
| `JWT_EXPIRATION_MINUTES` | `60` |
| `CORS_ALLOWED_ORIGINS` | The final public app origin, e.g. `https://your-generated-domain.up.railway.app` |

Railway supplies `PORT`; the API listens on it. Do not commit production secrets to GitHub or paste them into ChatGPT. Do not use the development secret from `application.properties` in production.

## 3. Generate the public domain
In the application service's Networking / Public Networking settings, generate a Railway domain. Use HTTPS. Set `CORS_ALLOWED_ORIGINS` to that exact origin and redeploy if the domain was generated after the first deployment.

## 4. Verify after deployment
- Open `https://YOUR-DOMAIN/api/health`; expect JSON with `"status":"UP"`.
- Open `https://YOUR-DOMAIN`; the Skill Finder login page should load.
- Register a test account, sign out, then sign in.
- Upload a test resume and verify that its profile persists after signing out and back in.
- Save a job and create an application tracker record; verify they persist.
- Create a second test account and verify it cannot see the first account's profile, saved jobs or application records.
- Check Railway deployment logs for Flyway migration success and Spring Boot startup.

## Database migration
The PostgreSQL profile runs Flyway migration `V1__create_user_data_tables.sql` and sets Hibernate schema handling to `validate`. Local H2 development continues to use Hibernate `update`; the PostgreSQL production database is not silently modified by Hibernate.

## Important current product limitations
This is an MVP deployment, not a production-hardened recruitment service. Job listings are still sample data. Before inviting real users, complete a security review, add rate limiting and account recovery, define resume retention/deletion policies, set up database backups, and review privacy/legal obligations.

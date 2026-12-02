# Contributing to Online Learning Platform (OLP)

## Branching & Commits
- Always work on a feature branch (never commit directly to `main`).
- Use Conventional Commit prefixes: `feat(...)`, `fix(...)`, `test(...)`, `docs(...)`, `chore(...)`.
- Never run `git add .` blindly; stage explicit file paths and never commit `backend/src/main/resources/application.properties` or `.env` files.

## Running Checks Locally
- **Backend:** `mvn test -B` inside `backend/`
- **Frontend:** `npm run build` inside `frontend/focotech-react/`

## Database Migrations
- `spring.jpa.hibernate.ddl-auto=validate` is strictly enforced.
- Add sequential Flyway migrations under `backend/src/main/resources/db/migration/V{N}__name.sql` and keep `db/01-schema.sql` and `db/02-indexes.sql` in sync.

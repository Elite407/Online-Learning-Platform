## Summary
<!-- Describe what this PR changes and why. -->

Closes #

## Type of Change
- [ ] Bug fix
- [ ] New feature
- [ ] Database migration (`backend/src/main/resources/db/migration/` + `db/01-schema.sql`)
- [ ] Refactor / Tests / Documentation

## Verification Checklist
- [ ] Ran `mvn test -B` in `backend/` with 0 failures
- [ ] Ran `npm run build` in `frontend/focotech-react/` (if frontend modified)
- [ ] Did NOT stage `backend/src/main/resources/application.properties` or any secrets
- [ ] Flyway migrations follow sequential numbering (`V{N}__description.sql`) with no duplicate versions

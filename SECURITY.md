# Security Policy

## Reporting a Vulnerability
Do **not** open a public GitHub issue for security vulnerabilities, credential leaks, or authentication bypasses. Report them privately to the repository maintainers.

## Secret Hygiene
- Automated **Gitleaks** secret scanning runs on every pull request in CI.
- Production secrets (`SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, `BREVO_API_KEY`, `S3_SECRET_KEY`) must only be supplied via environment variables.

# Admin portal, sign in / sign up, and landing page

This change builds on the `claude-integration` branch snapshot. Nothing in the
student or instructor portals changed.

## Admin portal (pages 18–25)

`src/components/admin/` replaces `AdminDashboard.jsx` for `admin` and `sub_admin`
users. It uses the same shell, components, CSS and `#dashboard/<page>/<tab>`
routing as the student and instructor portals.

| Page | Route | What it covers |
|---|---|---|
| Overview | `#dashboard` | Platform metrics, the four review queues (click through), instructor performance, CSV export |
| People & roles | `people/users`, `people/roles` | Directory with search/role/status filters, create/edit, suspend/reactivate, password reset, delete; admin role assignment and revocation |
| Approvals | `approvals/instructors`, `…/payout-accounts`, `…/bank-accounts` | Instructor applications with credentials; payout-account verification (both identity checks required to approve); demo bank-account review |
| Courses | `courses/catalog`, `courses/associations` | Status filter, approve, send back (request changes or reject, with feedback), unpublish, archive, delete, teaching team; co-instructor requests |
| Exams & safety | `safety/reports`, `…/questions`, `…/exams`, `…/attempts` | Content moderation (keep, edit, remove), escalated question reports, exam schedules with monitoring logs, flagged attempts with timeline and invalidation |
| Payments & payouts | `payments/ledger`, `…/refunds`, `…/payouts` | Reconciliation, orders with receipts, commission invoices and dispute evidence, discretionary refunds; refund queue with partial approvals; settle, hold and release payouts |
| Pricing & promotions | `pricing/policy`, `…/coupons`, `…/governance` | Commission, tax, default price, per-course price, demo FX rate; coupons; retention and withholding policy |
| Platform & audit | `platform/settings`, `…/communications`, `…/integrations`, `…/privacy`, `…/audit` | Settings, announcements (two-step publish), email templates with preview, integrations with health check, retention rules, data export and anonymisation, audit log grouped by day |

Every endpoint is the same one the previous admin screens called (see
`admin/adminApi.jsx`). Destructive or irreversible actions use an in-page
confirmation, and holds, rejections, invalidations and refund decisions require
a written reason. All `window.prompt` and `window.confirm` calls are gone.

`AdminDashboard.jsx`, `AdminWorkspace.jsx`, `AdminOverview.jsx`,
`AdminRecordTools.jsx`, `AdminAuditLogs.jsx`, `PaymentGovernance.jsx` and
`PaymentPolicies.jsx` are left in place. Students still use `PaymentPolicies`;
delete the admin-only ones once you're happy with the new portal.

## Sign in / sign up

`SignInPage.jsx` and `OtpAuthModal.jsx` keep all of their logic. Only the
markup and styling changed (`components/auth/auth.css`).

- `#signup` now opens the sign-up form directly. The tabs keep the address in
  step, so reloads land on the right form.
- The left panel's headline changes with the mode: sign in, learn, teach,
  password reset, or phone verification.
- The "120,000+ developers" claim is removed, because there is no data behind it.

## Landing page

`components/landing/` replaces the old `Header`, `HeroSection`, `StatsBanner`,
`Features`, `DashboardPreview`, `RecommendedCourses`, `Testimonials`,
`CtaBanner` and `Footer` on the home route. Those files are left unused.

The page uses only `GET /courses` and `GET /certificates/verify/{code}`. There are
no invented stats or testimonials.

## Try it

```bash
cd frontend/focotech-react
npm run build          # not run here: no network for npm install
npm run dev
# sample data, no backend:
#   /landing-preview.html   /admin-preview.html   /student-preview.html   /instructor-preview.html
```

`index.html` now also loads the Bricolage Grotesque display font from Google Fonts.

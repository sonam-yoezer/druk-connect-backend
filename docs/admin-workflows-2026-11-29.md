# Admin workflows — 29 November 2026

## Implemented plan

1. Vouch withdrawal appeals: the first approved withdrawal permits normal recovery. From the second approved withdrawal onward, each new approval requires a new appeal before full login access or requesting or receiving further vouches. Remaining active vouches do not waive this appeal. Normal login issues only a scoped recovery token while an appeal is required; existing access tokens and refresh tokens also cannot bypass this restriction. Approval applies to that withdrawal count only. Existing requests and signup invitations cannot bypass the gate. A private, hashed-token email link opens a form whose email is sourced from the lister account. Links expire in 30 days; authenticated vouch recovery and the lister Vouches page also provide the appeal form.
2. Admin case tables: Feedback, Scam reports, Withdrawn vouches, and separate Scam/Vouch appeal tabs. Default All statuses retains access to older records; status and inclusive UTC date filters, counts, pagination, expandable reasons/evidence, linked reporter/withdrawal history, and admin service details including inactive services are available.
3. CSV and XLSX exports use the same server filters across all pages, with an explicit 10,000-record limit. XLSX embeds available profile photos, feedback screenshots, or a source service photo when no profile photo exists. JPEG, PNG, and WebP are supported. Missing image files retain an explanatory photo URL. CSV neutralizes spreadsheet formulas. Exports are admin-only and include contact information visible to authorized admins.
4. Feedback status updates require a reason. The reason is persisted, included in notification emails, and retained in status history. Rejected vouch appeal resubmissions retain earlier submissions and decisions separately.
5. Website visits: POST `/api/v1/public/visits` with a UUID `visitorId`. One browser visit per UTC day, deduplicated server-side. Raw visitor IDs and IPs are not stored. GET `/api/v1/admin/website-visits?days=30` supplies zero-filled daily/cumulative data for the admin graph. Frontend tracking runs on the production marketplace hosts. This is approximate audience activity, not unique people. No historical visits are fabricated.
6. The login vouch error includes a direct vouch recovery link.

## Deployment

Deploy backend and frontend together. Flyway automatically applies V6; no existing records are deleted. Keep `FRONTEND_URL=https://www.bhutanesemarketplace.au`, `BACKEND_URL=https://api.bhutanesemarketplace.au`, the frontend `NEXT_PUBLIC_BACKEND_URL`, and the existing working mail credentials. There are no new required environment variable names. Tracking begins when the updated frontend is deployed. Historical listers already at two or more approved withdrawals can appeal from recovery or the Vouches page.

## Verification

The implementation has integration coverage for the first/second withdrawal threshold, outstanding vouch requests, voluntary vouches, token expiry/tampering, account email binding, appeal resubmission history, admin authorization, date/status filters, CSV formula escaping, embedded XLSX photos, feedback email reasons, daily visit deduplication, and zero-filled graph data. The application smoke test now uses an isolated H2 database instead of the configured application database. PostgreSQL V1–V6 migration and Hibernate validation were checked in a disposable local schema.

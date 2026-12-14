# Account types, states, admin directory and lister sharing

## Deploy

1. Run `src/main/resources/db/migration/V9__account_phone_types_and_states.sql` against the target PostgreSQL database **as the owner of the users table**, in one transaction. The repository’s local and prod properties disable Flyway; leaving that setting unchanged means deploying the code will not execute SQL automatically.
2. Deploy/restart the backend, then deploy the frontend. No new API credentials or environment variables are required for these features.

V9 was applied to local `localhost:5432/druk_connect`; all 16 existing account rows were retained. Production/Neon was not changed. The SQL can be rerun if applied manually before enabling Flyway later. Applied migrations V1–V8 were not edited. If using automatic Flyway in a different environment, it can apply V9 normally.

V9 adds a nullable `users.state`, validates the eight Australian state/territory codes, replaces single-column phone uniqueness with `UNIQUE(phone_number, access_type)`, and indexes state/account type. Email uniqueness remains global. It does not delete, merge, or assign guessed states to existing accounts.

## Accounts and signup

One phone number can belong to one BUYER account and one LISTER account. Two accounts with the same phone and same type are rejected with HTTP 409 `PHONE_ACCESS_TYPE_EXISTS`; the frontend displays the message next to Mobile number. Contact-change verification follows the same uniqueness rule. Common Australian mobile forms are normalized to `+61…`.

Each account still needs its own email. Email sign-in selects the account unambiguously. API phone sign-in returns `PHONE_LOGIN_AMBIGUOUS` when both types use that phone, instructing the member to use their email. Existing single-account phone sign-in still works.

Both signup roles use the same form and state selector: ACT, NSW, NT, QLD, SA, TAS, VIC, WA. State is mandatory for new signups; existing members can set it in Profile and privacy. Accounts sharing a phone cannot vouch for each other or review their own service through the other account.

WhatsApp verification remains paused. No paid messaging provider was enabled and existing verification settings were not changed.

## Admin directory

Open **Admin → Users**, also linked from Overview. The directory supports name/email/phone search, state, account type and status filters, pagination, and an account-details dialog. Active administrators can view contacts even when hidden publicly. Password hashes, OTPs and session/reset tokens are never returned.

The summary counts accounts, not unique people: a Buyer and Lister account sharing a phone count as two. State breakdowns include Not provided for legacy accounts. Admin API responses use no-store and require both an admin-authorised token and a current active ADMIN assignment.

- `GET /api/v1/admin/users?q=&state=&accessType=&status=&page=1&size=20`
- `GET /api/v1/admin/users/stats`
- `GET /api/v1/admin/users/{id}`

## Shared lister profiles

Listers can use **Share profile** and **View public profile** from their account hub and Profile and privacy. Their name in listing details also links to `/listers/{id}`. Sharing uses the native share sheet when available, otherwise copies the URL or shows a selectable link.

The profile shows the lister photo, bio, area/state, membership date, active vouch count, and paginated ACTIVE listings. Inactive, non-lister and scam-restricted profiles are unavailable. Public metadata includes the name, bio and profile image for link previews.

Contact details remain members-only and respect the lister's visibility flags. Public profile HTML/API responses never contain contacts. Signed-in active members can see only contacts that the lister has made visible. Admin-only private contacts belong exclusively in the admin directory.

- `GET /api/v1/public/listers/{id}?page=1&size=12` — public, without contacts.
- `GET /api/v1/listers/{id}/profile?page=1&size=12` — active members, privacy-filtered contacts.

Validation included 166 backend tests, PostgreSQL upgrade/schema validation with legacy records, frontend TypeScript/lint/build checks, and fixture-backed browser checks for signup, directory filtering/details and public profiles.

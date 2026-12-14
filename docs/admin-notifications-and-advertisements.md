# Admin email alerts and home-page advertisements

Deploy both the backend and the updated `bhutanese-marketplace` frontend. Flyway migration V7 adds `advertisements`, `advertisement_images`, and `admin_approval_emails`; it does not modify existing submission records.

## Admin notifications

New review submissions, scam reports, scam appeals, vouch appeals (including resubmissions), vouch withdrawal requests, and feedback submissions queue an individual branded email for each active ADMIN account. Recipients come from active `roles`/`user_roles` assignments and active `users`; no separate admin-address environment variable is needed. The email links to the matching page in the new admin dashboard.

Notifications are saved in the submission's database transaction. The background dispatcher sees them after commit, normally within 15 seconds, and retries SMTP failures with exponential backoff (30 seconds up to one hour). It rechecks administrator access before sending. Delivery is at least once: an SMTP success followed by a process crash before database commit can result in a duplicate on retry.

Keep the existing SMTP environment configuration and `MAIL_ENABLED=true`. Set `FRONTEND_URL=https://www.bhutanesemarketplace.au` so admin links use the deployed site. A missing active ADMIN recipient produces a warning; SMTP failures log notification IDs and remain in the queue. Existing submissions are not emailed retroactively.

For troubleshooting, inspect counts without displaying submission contents:

```sql
SELECT count(*) FILTER (WHERE sent_at IS NOT NULL) AS sent,
       count(*) FILTER (WHERE sent_at IS NULL AND NOT cancelled) AS pending,
       count(*) FILTER (WHERE cancelled) AS cancelled
FROM admin_approval_emails;
```

## Advertisements

Open **Admin → Advertisements**. Any active admin can create and edit multiple ads, upload up to five JPEG/PNG/WebP photos (5 MB and 24 megapixels each), set ordering, and publish/hide or schedule dates. Drafts are private, including their image endpoints. Existing edit versions prevent concurrent admins from silently overwriting each other's changes.

The ad editor and public banner do not show a destination button. One photo is sufficient; five is the maximum, not a minimum. Long descriptions show at most two sentences or 280 characters, with an inline Read more / Read less toggle. Photos stay centered without cropping or stretching when text expands.

Published ads appear in the old testing-notice position on the home page, with navigation between ads and photos. Hidden, future, and expired ads are excluded. With no published ads, the space is omitted. Public images use Next.js resizing; admin draft previews use authenticated requests. Existing home-page tabs refresh their ad list when focused.

Photos default to `${app.storage.listing-images-dir}/ads`. With the existing Render disk configuration:

```text
LISTING_IMAGES_DIR=/var/data/uploads/listings
```

the ad directory is `/var/data/uploads/listings/ads`; it survives redeploys on that mounted disk. Optionally override with `AD_IMAGES_DIR=/var/data/uploads/ads`. Do not point storage at `/app`, `/tmp`, or an unmounted directory. Database backups do not include photo files. File replacement/deletion removes old photos after transaction commit; failed uploads clean up newly created files on rollback.

APIs:

- `GET /api/v1/public/advertisements` and `/images/{id}`: published ads and photos.
- `GET /api/v1/admin/advertisements?page=1&size=20`: admin list.
- `POST /api/v1/admin/advertisements` and `PUT /{id}`: multipart JSON `data` part plus optional `images` files.
- `DELETE /api/v1/admin/advertisements/{id}`: delete ad and photos.
- `GET /api/v1/admin/advertisements/images/{id}`: authenticated draft preview.

Update JSON uses `keepImageIds` to retain photos and the returned `version` to detect stale edits. Omitting `keepImageIds` retains existing photos; an empty array removes them.

## Validation notes

The backend regression suite plus new ad, authorization, submission-flow, and queued-mail tests passed (152 tests). Frontend TypeScript, changed-file ESLint, and the production webpack build passed. Mail tests use a mocked SMTP sender and do not send real messages.

The original V4 coverage migration and V6 admin-workflow migration have been restored with checksums matching the existing local Flyway history. Favourites now uses V8, avoiding the duplicate V6 version. V7/V8 tolerate the corresponding tables and indexes already being present; Hibernate still validates the schema. Do not run Flyway repair or disable validation to hide differing applied migrations.

The existing local feature tables had been created by PostgreSQL role `postgres`, while the backend connects as `root`. The application role needs SELECT, INSERT, UPDATE and DELETE on `admin_approval_emails`, `advertisements`, `advertisement_images`, and `listing_favourites`. These local grants were applied by the owner. On other environments, use the actual application role and database owner; no ownership transfer or superuser application account is required.

## Email slogans and swipe navigation

Email footers now use **All our services. One trusted place.** for general recipients and **Get vouched. Get trusted. Get known.** for lister recipients. Both HTML and plain-text alternatives carry the appropriate slogan. Recipient account type determines branding, including existing-account password reset and verification emails; mentioning a lister in a buyer/admin message does not change the recipient's slogan.

The home advertisement carousel supports touch swiping, mouse dragging, and keyboard left/right navigation without arrow buttons. It automatically rotates ads every 20 seconds, pauses during mouse hover or keyboard focus and when the browser tab is hidden, and respects reduced-motion preferences. Extra photos within an ad can also be swiped. Long descriptions remain expandable and the card height follows the visible content. No additional environment variables or database migrations are required for these changes.

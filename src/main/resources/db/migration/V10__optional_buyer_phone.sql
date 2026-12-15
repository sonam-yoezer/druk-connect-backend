-- Phone number is optional for BUYER accounts (still mandatory for LISTER accounts, enforced by the API).
-- The UNIQUE (phone_number, access_type) constraint allows multiple NULLs in PostgreSQL.
ALTER TABLE "users" ALTER COLUMN "phone_number" DROP NOT NULL;
ALTER TABLE "users" DROP CONSTRAINT IF EXISTS "ck_users_lister_phone_required";
ALTER TABLE "users" ADD CONSTRAINT "ck_users_lister_phone_required"
  CHECK (access_type <> 'LISTER' OR phone_number IS NOT NULL);

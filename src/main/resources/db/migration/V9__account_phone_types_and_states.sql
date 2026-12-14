ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "state" varchar(3);
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='users'::regclass AND conname='ck_users_australian_state') THEN
  ALTER TABLE "users" ADD CONSTRAINT "ck_users_australian_state" CHECK ("state" IS NULL OR "state" IN ('ACT','NSW','NT','QLD','SA','TAS','VIC','WA'));
 END IF;
END $$;
DO $$
DECLARE phone_att smallint; rule record;
BEGIN
 SELECT attnum INTO phone_att FROM pg_attribute WHERE attrelid='users'::regclass AND attname='phone_number';
 FOR rule IN SELECT conname FROM pg_constraint WHERE conrelid='users'::regclass AND contype='u' AND conkey=ARRAY[phone_att] LOOP
  EXECUTE format('ALTER TABLE users DROP CONSTRAINT %I',rule.conname);
 END LOOP;
 FOR rule IN SELECT i.indexrelid::regclass AS index_name FROM pg_index i WHERE i.indrelid='users'::regclass AND i.indisunique AND NOT i.indisprimary AND i.indnkeyatts=1 AND i.indkey[0]=phone_att LOOP
  EXECUTE format('DROP INDEX %s',rule.index_name);
 END LOOP;
END $$;
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='users'::regclass AND conname='uk_users_phone_access_type') THEN
  ALTER TABLE "users" ADD CONSTRAINT "uk_users_phone_access_type" UNIQUE ("phone_number","access_type");
 END IF;
END $$;
CREATE INDEX IF NOT EXISTS "idx_users_state_access" ON "users" ("state","access_type");

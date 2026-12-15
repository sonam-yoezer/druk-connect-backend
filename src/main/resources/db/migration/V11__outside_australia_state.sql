-- Members living outside Australia pick "Outside Australia", stored as state = 'OUTSIDE'.
ALTER TABLE "users" ALTER COLUMN "state" TYPE varchar(10);
ALTER TABLE "users" DROP CONSTRAINT IF EXISTS "ck_users_australian_state";
ALTER TABLE "users" ADD CONSTRAINT "ck_users_australian_state"
  CHECK ("state" IS NULL OR "state" IN ('ACT','NSW','NT','QLD','SA','TAS','VIC','WA','OUTSIDE'));

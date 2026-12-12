CREATE TABLE IF NOT EXISTS "advertisements" (
 "id" char(36) PRIMARY KEY,"title" varchar(160) NOT NULL,"description" varchar(2000),"action_label" varchar(60),"action_url" varchar(2000),
 "active" boolean NOT NULL,"sort_order" integer NOT NULL,"starts_at" timestamp(6) with time zone,"ends_at" timestamp(6) with time zone,
 "created_by" char(36) NOT NULL REFERENCES "users"("id"),"updated_by" char(36) NOT NULL REFERENCES "users"("id"),
 "created_at" timestamp(6) with time zone NOT NULL,"updated_at" timestamp(6) with time zone NOT NULL,"version" bigint NOT NULL
);
DO $$
BEGIN
 IF to_regclass('"idx_ads_public_order"') IS NULL THEN
  CREATE INDEX IF NOT EXISTS "idx_ads_public_order" ON "advertisements"("active","sort_order");
 END IF;
END $$;
CREATE TABLE IF NOT EXISTS "advertisement_images" (
 "id" char(36) PRIMARY KEY,"advertisement_id" char(36) NOT NULL REFERENCES "advertisements"("id"),
 "image_path" varchar(500) NOT NULL,"content_type" varchar(100) NOT NULL,"sort_order" integer NOT NULL
);
DO $$
BEGIN
 IF to_regclass('"idx_ad_images_parent"') IS NULL THEN
  CREATE INDEX IF NOT EXISTS "idx_ad_images_parent" ON "advertisement_images"("advertisement_id","sort_order");
 END IF;
END $$;
CREATE TABLE IF NOT EXISTS "admin_approval_emails" (
 "id" char(36) PRIMARY KEY,"event_key" varchar(200) NOT NULL,"admin_user_id" char(36) NOT NULL REFERENCES "users"("id"),
 "subject" varchar(300) NOT NULL,"body" text NOT NULL,"attempts" integer NOT NULL,"created_at" timestamp(6) with time zone NOT NULL,
 "next_attempt_at" timestamp(6) with time zone NOT NULL,"sent_at" timestamp(6) with time zone,"last_error" varchar(200),"cancelled" boolean NOT NULL,
 CONSTRAINT "uk_admin_approval_email_event" UNIQUE("event_key","admin_user_id")
);
DO $$
BEGIN
 IF to_regclass('"idx_admin_approval_email_due"') IS NULL THEN
  CREATE INDEX IF NOT EXISTS "idx_admin_approval_email_due" ON "admin_approval_emails"("sent_at","cancelled","next_attempt_at");
 END IF;
END $$;

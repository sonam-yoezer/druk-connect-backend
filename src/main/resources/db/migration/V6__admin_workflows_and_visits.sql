CREATE TABLE "lister_vouch_appeals" (
 "id" char(36) PRIMARY KEY, "lister_user_id" char(36) NOT NULL REFERENCES "users"("id"), "withdrawal_count" bigint NOT NULL,
 "status" varchar(30) NOT NULL, "appeal_reason" varchar(3000), "token_hash" varchar(64) UNIQUE, "token_expires_at" timestamp(6) with time zone,
 "created_at" timestamp(6) with time zone NOT NULL, "submitted_at" timestamp(6) with time zone, "moderated_at" timestamp(6) with time zone,
 "moderated_by_user_id" char(36) REFERENCES "users"("id"), "moderation_reason" varchar(1000), UNIQUE("lister_user_id","withdrawal_count")
);
CREATE INDEX "idx_lister_vouch_appeals_status_date" ON "lister_vouch_appeals"("status","created_at");
ALTER TABLE "platform_feedback" ADD COLUMN "status_reason" varchar(2000);
CREATE TABLE "feedback_status_history" (
 "id" char(36) PRIMARY KEY, "feedback_id" char(36) NOT NULL REFERENCES "platform_feedback"("id"),
 "previous_status" varchar(30) NOT NULL, "status" varchar(30) NOT NULL, "reason" varchar(2000) NOT NULL,
 "admin_user_id" char(36) NOT NULL REFERENCES "users"("id"), "changed_at" timestamp(6) with time zone NOT NULL
);
CREATE INDEX "idx_feedback_history" ON "feedback_status_history"("feedback_id","changed_at");
CREATE TABLE "website_visit_events" ("id" char(36) PRIMARY KEY, "visit_date" date NOT NULL, "visitor_hash" varchar(64) NOT NULL, UNIQUE("visit_date","visitor_hash"));
CREATE INDEX "idx_website_visits_date" ON "website_visit_events"("visit_date");
CREATE TABLE "vouch_appeal_decisions" (
 "id" char(36) PRIMARY KEY, "appeal_id" char(36) NOT NULL REFERENCES "lister_vouch_appeals"("id"), "appeal_reason" varchar(3000) NOT NULL,
 "status" varchar(30) NOT NULL, "reason" varchar(1000) NOT NULL, "admin_user_id" char(36) NOT NULL REFERENCES "users"("id"), "changed_at" timestamp(6) with time zone NOT NULL
);
CREATE INDEX "idx_vouch_appeal_decisions" ON "vouch_appeal_decisions"("appeal_id","changed_at");

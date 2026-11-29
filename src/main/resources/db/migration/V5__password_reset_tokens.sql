CREATE TABLE "password_reset_tokens" (
    "id" char(36) PRIMARY KEY,
    "user_id" char(36) NOT NULL UNIQUE REFERENCES "users" ("id"),
    "token_hash" varchar(64) NOT NULL UNIQUE,
    "email_snapshot" varchar(254) NOT NULL,
    "requested_at" timestamp(6) with time zone NOT NULL,
    "expires_at" timestamp(6) with time zone NOT NULL,
    "consumed_at" timestamp(6) with time zone
);

-- Listings a member has saved ("favourites"). One row per member and listing.
CREATE TABLE "listing_favourites" (
    "id" char(36) PRIMARY KEY,
    "user_id" char(36) NOT NULL REFERENCES "users" ("id"),
    "listing_id" char(36) NOT NULL REFERENCES "listings" ("id"),
    "created_at" timestamp(6) with time zone NOT NULL,
    CONSTRAINT "uk_listing_favourite_user_listing" UNIQUE ("user_id", "listing_id")
);

CREATE INDEX "ix_listing_favourite_user_date" ON "listing_favourites" ("user_id", "created_at");
CREATE INDEX "ix_listing_favourite_listing" ON "listing_favourites" ("listing_id");

-- V7__add_product_requires_expiry.sql
-- Persist product expiration requirement flag for FEFO inbound validation.
-- Version 7 avoids collision with db/seed/V6__seed_demo_data.sql in local/dev profiles.

ALTER TABLE products
    ADD COLUMN requires_expiry BOOLEAN NOT NULL DEFAULT FALSE;

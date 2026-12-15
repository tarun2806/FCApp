-- Phase 7 support operations (OPS-45/46/47): SLA first-response stamp on
-- tickets and a support-updates notification preference.

-- First staff reply timestamp drives the first-response SLA sweep; NULL
-- means no staff reply yet (resolution SLA uses created_at/resolved_at).
ALTER TABLE support_tickets
    ADD COLUMN first_staff_reply_at DATETIME(6) NULL;

-- OPS-47: customers can opt out of support-ticket reply notifications.
ALTER TABLE users
    ADD COLUMN notify_support_updates TINYINT(1) NOT NULL DEFAULT 1;

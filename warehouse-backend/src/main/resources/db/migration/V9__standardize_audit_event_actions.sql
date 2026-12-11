-- V9__standardize_audit_event_actions.sql
-- Normalize legacy past-tense audit_events actions to standardized imperative verbs
-- without modifying already-released db/seed/V6__seed_demo_data.sql checksums.

UPDATE audit_events SET action = 'CREATE'     WHERE action = 'CREATED';
UPDATE audit_events SET action = 'UPDATE'     WHERE action = 'UPDATED';
UPDATE audit_events SET action = 'DEACTIVATE' WHERE action = 'DEACTIVATED';
UPDATE audit_events SET action = 'ACCEPT'     WHERE action = 'ACCEPTED';
UPDATE audit_events SET action = 'COMPLETE'   WHERE action = 'COMPLETED';
UPDATE audit_events SET action = 'CANCEL'     WHERE action = 'CANCELLED';

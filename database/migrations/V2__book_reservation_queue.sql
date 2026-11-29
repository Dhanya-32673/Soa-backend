-- ==============================================================================
-- Bibliotech Academic Circulation Platform - Database Migration V2
-- Feature: Book Reservation Queue Management & In-App Notifications
-- Safe & Idempotent: Preserves all existing auth_users, users, book, loans, fine data.
-- ==============================================================================

-- 1. Safely extend auth_users role constraint to support FACULTY priority alongside STUDENT and LIBRARIAN
ALTER TABLE IF EXISTS auth_users
    DROP CONSTRAINT IF EXISTS auth_users_role_check;

ALTER TABLE IF EXISTS auth_users
    ADD CONSTRAINT auth_users_role_check
    CHECK (role::text = ANY (ARRAY['STUDENT'::character varying, 'FACULTY'::character varying, 'LIBRARIAN'::character varying]::text[]));

-- 2. Per-book queue lock table for serialized concurrent reservation/return orchestration
CREATE TABLE IF NOT EXISTS book_queue_locks (
    book_id BIGINT PRIMARY KEY,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 3. Book Reservations table
CREATE TABLE IF NOT EXISTS book_reservations (
    id BIGSERIAL PRIMARY KEY,
    reservation_number VARCHAR(64) NOT NULL UNIQUE,
    book_id BIGINT NOT NULL,
    book_title VARCHAR(255),
    book_author VARCHAR(255),
    user_id BIGINT NOT NULL,
    username VARCHAR(100),
    reservation_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    queue_position INTEGER,
    priority VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    assigned_date TIMESTAMP,
    expiry_date TIMESTAMP,
    notification_status VARCHAR(32) NOT NULL DEFAULT 'NONE',
    assigned_loan_id BIGINT,
    completed_loan_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_reservation_priority CHECK (priority IN ('FACULTY', 'STUDENT')),
    CONSTRAINT chk_reservation_status CHECK (status IN ('WAITING', 'READY_FOR_PICKUP', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT chk_notification_status CHECK (notification_status IN ('NONE', 'SENT', 'READ'))
);

-- Ensure only ONE active reservation (WAITING or READY_FOR_PICKUP) per user per book at database level
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_reservation_user_book
    ON book_reservations (user_id, book_id)
    WHERE status IN ('WAITING', 'READY_FOR_PICKUP');

-- Ensure return-triggered assignment is idempotent per returned loan
CREATE UNIQUE INDEX IF NOT EXISTS uq_reservation_assigned_loan
    ON book_reservations (assigned_loan_id)
    WHERE assigned_loan_id IS NOT NULL;

-- Performance indexes for queue ordering, lookup, and expiration sweep
CREATE INDEX IF NOT EXISTS idx_res_book_status_priority_created
    ON book_reservations (book_id, status, priority, created_at, id);

CREATE INDEX IF NOT EXISTS idx_res_user_status
    ON book_reservations (user_id, status);

CREATE INDEX IF NOT EXISTS idx_res_expiry
    ON book_reservations (status, expiry_date);

-- 4. Persistent In-App Notifications table for Reservation availability & expiry alerts
CREATE TABLE IF NOT EXISTS reservation_notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    reservation_id BIGINT NOT NULL REFERENCES book_reservations(id) ON DELETE CASCADE,
    book_id BIGINT NOT NULL,
    book_title VARCHAR(255) NOT NULL,
    notification_type VARCHAR(32) NOT NULL,
    message TEXT NOT NULL,
    pickup_deadline TIMESTAMP,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_notification_res_type UNIQUE (reservation_id, notification_type)
);

CREATE INDEX IF NOT EXISTS idx_notif_user_read_created
    ON reservation_notifications (user_id, is_read, created_at DESC);

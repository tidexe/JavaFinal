-- =====================================================================
-- V3 : query-plan indexes for catalogue ordering, returns and overdue scan
-- =====================================================================

CREATE INDEX `idx_book_created_at` ON `book` (`created_at`);

CREATE INDEX `idx_borrow_return_date` ON `borrow_record` (`return_date`);

CREATE INDEX `idx_borrow_status_due_date` ON `borrow_record` (`status`, `due_date`);

-- =====================================================================
-- Library Management System - Database Schema
-- Engine   : MySQL 8.0+ (InnoDB, utf8mb4)
-- Charset  : utf8mb4 / utf8mb4_0900_ai_ci
-- Version  : 1.0
-- Notes    : Run as a user with CREATE/ALTER privileges.
--            For production use Flyway/Liquibase migrations instead of
--            executing this file by hand.
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `library_db`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `library_db`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------
-- 1. sys_user : all login accounts (readers, librarians, admins)
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  `username`      VARCHAR(50)     NOT NULL                COMMENT 'Login name, unique',
  `password_hash` VARCHAR(100)    NOT NULL                COMMENT 'BCrypt hash',
  `role`          VARCHAR(20)     NOT NULL DEFAULT 'READER' COMMENT 'READER | LIBRARIAN | ADMIN',
  `status`        TINYINT         NOT NULL DEFAULT 1      COMMENT '1 = active, 0 = disabled',
  `last_login_at` DATETIME        NULL                    COMMENT 'Last successful login',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_role` (`role`),
  CONSTRAINT `chk_sys_user_role`   CHECK (`role` IN ('READER', 'LIBRARIAN', 'ADMIN')),
  CONSTRAINT `chk_sys_user_status` CHECK (`status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Login accounts';

-- ---------------------------------------------------------------------
-- 2. reader : reader profile, 1:1 with sys_user
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `reader`;
CREATE TABLE `reader` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`    BIGINT UNSIGNED NOT NULL                COMMENT 'FK -> sys_user.id',
  `card_no`    VARCHAR(20)     NOT NULL                COMMENT 'Library card number, unique',
  `name`       VARCHAR(50)     NOT NULL,
  `email`      VARCHAR(100)    NULL,
  `phone`      VARCHAR(20)     NULL,
  `max_borrow` INT UNSIGNED    NOT NULL DEFAULT 5      COMMENT 'Concurrent borrow quota',
  `status`     TINYINT         NOT NULL DEFAULT 1      COMMENT '1 = active, 0 = disabled',
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reader_user_id` (`user_id`),
  UNIQUE KEY `uk_reader_card_no` (`card_no`),
  KEY `idx_reader_name`  (`name`),
  KEY `idx_reader_phone` (`phone`),
  KEY `idx_reader_status` (`status`),
  CONSTRAINT `fk_reader_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_reader_status` CHECK (`status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Reader profiles';

-- ---------------------------------------------------------------------
-- 3. book_category : hierarchical categories
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `book_category`;
CREATE TABLE `book_category` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name`       VARCHAR(50)     NOT NULL,
  `code`       VARCHAR(20)     NOT NULL                COMMENT 'Short code, unique',
  `parent_id`  BIGINT UNSIGNED NULL                    COMMENT 'NULL = top level',
  `sort_order` INT             NOT NULL DEFAULT 0,
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_book_category_code` (`code`),
  KEY `idx_book_category_parent` (`parent_id`),
  CONSTRAINT `fk_book_category_parent` FOREIGN KEY (`parent_id`) REFERENCES `book_category` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Book categories';

-- ---------------------------------------------------------------------
-- 4. book : catalogue and stock
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `book`;
CREATE TABLE `book` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `isbn`            VARCHAR(20)     NOT NULL                COMMENT 'ISBN, unique',
  `title`           VARCHAR(200)    NOT NULL,
  `author`          VARCHAR(100)    NOT NULL,
  `publisher`       VARCHAR(100)    NULL,
  `publish_date`    DATE            NULL,
  `category_id`     BIGINT UNSIGNED NOT NULL                COMMENT 'FK -> book_category.id',
  `total_stock`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT 'Owned copies',
  `available_stock` INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT 'Copies on shelf',
  `cover_url`       VARCHAR(255)    NULL,
  `location`        VARCHAR(50)     NULL                    COMMENT 'Shelf code, e.g. A2-03-11',
  `description`     TEXT            NULL,
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '1 = on shelf, 0 = off shelf',
  `version`         INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT 'Optimistic lock for stock updates',
  `created_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_book_isbn` (`isbn`),
  KEY `idx_book_title`       (`title`),
  KEY `idx_book_author`      (`author`),
  KEY `idx_book_category_id` (`category_id`),
  KEY `idx_book_status_stock` (`status`, `available_stock`),
  KEY `idx_book_created_at` (`created_at`),
  CONSTRAINT `fk_book_category` FOREIGN KEY (`category_id`) REFERENCES `book_category` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_book_status` CHECK (`status` IN (0, 1)),
  CONSTRAINT `chk_book_stock`  CHECK (`available_stock` <= `total_stock`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Book catalogue';

-- ---------------------------------------------------------------------
-- 5. borrow_record : circulation records
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `borrow_record`;
CREATE TABLE `borrow_record` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `reader_id`   BIGINT UNSIGNED NOT NULL                COMMENT 'FK -> reader.id',
  `book_id`     BIGINT UNSIGNED NOT NULL                COMMENT 'FK -> book.id',
  `borrow_date` DATETIME        NOT NULL,
  `due_date`    DATETIME        NOT NULL,
  `return_date` DATETIME        NULL                    COMMENT 'NULL while not returned',
  `status`      VARCHAR(20)     NOT NULL DEFAULT 'BORROWED' COMMENT 'BORROWED | OVERDUE | RETURNED',
  `renew_count` INT UNSIGNED    NOT NULL DEFAULT 0,
  `fine_amount` DECIMAL(10, 2)  NOT NULL DEFAULT 0.00,
  `remark`      VARCHAR(255)    NULL,
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_borrow_reader_status` (`reader_id`, `status`),
  KEY `idx_borrow_book_status`   (`book_id`, `status`),
  KEY `idx_borrow_due_date`      (`due_date`),
  KEY `idx_borrow_status`        (`status`),
  KEY `idx_borrow_borrow_date`   (`borrow_date`),
  KEY `idx_borrow_return_date`   (`return_date`),
  KEY `idx_borrow_status_due_date` (`status`, `due_date`),
  CONSTRAINT `fk_borrow_reader` FOREIGN KEY (`reader_id`) REFERENCES `reader` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_borrow_book` FOREIGN KEY (`book_id`) REFERENCES `book` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_borrow_status` CHECK (`status` IN ('BORROWED', 'OVERDUE', 'RETURNED')),
  CONSTRAINT `chk_borrow_dates`  CHECK (`due_date` >= `borrow_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Borrow / return records';

-- ---------------------------------------------------------------------
-- 6. fine : overdue fines, 1:1 with a borrow record
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `fine`;
CREATE TABLE `fine` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `borrow_id`  BIGINT UNSIGNED NOT NULL                COMMENT 'FK -> borrow_record.id',
  `amount`     DECIMAL(10, 2)  NOT NULL DEFAULT 0.00,
  `status`     VARCHAR(20)     NOT NULL DEFAULT 'UNPAID' COMMENT 'UNPAID | PAID | WAIVED',
  `paid_at`    DATETIME        NULL,
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fine_borrow_id` (`borrow_id`),
  KEY `idx_fine_status` (`status`),
  CONSTRAINT `fk_fine_borrow` FOREIGN KEY (`borrow_id`) REFERENCES `borrow_record` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_fine_status` CHECK (`status` IN ('UNPAID', 'PAID', 'WAIVED')),
  CONSTRAINT `chk_fine_amount` CHECK (`amount` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Overdue fines';

-- ---------------------------------------------------------------------
-- 7. operation_log : audit trail for sensitive operations
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `operation_log`;
CREATE TABLE `operation_log` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT UNSIGNED NULL                    COMMENT 'Actor, NULL for system jobs',
  `action`      VARCHAR(50)     NOT NULL                COMMENT 'e.g. LOGIN, BOOK_CREATE, BORROW, RETURN',
  `target_type` VARCHAR(50)     NULL                    COMMENT 'e.g. BOOK, READER, BORROW',
  `target_id`   BIGINT UNSIGNED NULL,
  `detail`      JSON            NULL                    COMMENT 'Free-form payload',
  `ip_address`  VARCHAR(45)     NULL                    COMMENT 'IPv4 or IPv6',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_oplog_user_created` (`user_id`, `created_at`),
  KEY `idx_oplog_action`       (`action`),
  KEY `idx_oplog_created_at`   (`created_at`),
  CONSTRAINT `fk_oplog_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
    ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Audit log';

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
-- Seed data
-- =====================================================================
USE `library_db`;

-- Categories ------------------------------------------------------------
INSERT INTO `book_category` (`id`, `name`, `code`, `parent_id`, `sort_order`) VALUES
  (1, 'Computer Science', 'CS',    NULL, 10),
  (2, 'Literature',       'LIT',   NULL, 20),
  (3, 'Programming',      'PROG',  1,    1),
  (4, 'Databases',        'DB',    1,    2),
  (5, 'Novel',            'NOVEL', 2,    1);

-- Accounts --------------------------------------------------------------
-- The hashes below are PLACEHOLDERS. The dev-only Flyway migration
-- backend/src/main/resources/db/dev/V2__real_seed_passwords.sql (loaded only by the
-- `dev` profile) replaces them with real BCrypt hashes for the development password
-- "ChangeMe123!". Generate a real BCrypt hash before use, e.g.
--   new BCryptPasswordEncoder().encode("<your password>")
-- and never ship the default password in production.
INSERT INTO `sys_user` (`id`, `username`, `password_hash`, `role`, `status`) VALUES
  (1, 'admin',        '$2a$10$REPLACE_WITH_REAL_BCRYPT_HASH_ADMIN',        'ADMIN',     1),
  (2, 'librarian01',  '$2a$10$REPLACE_WITH_REAL_BCRYPT_HASH_LIBRARIAN01',  'LIBRARIAN', 1),
  (3, 'reader2026',   '$2a$10$REPLACE_WITH_REAL_BCRYPT_HASH_READER2026',   'READER',    1);

INSERT INTO `reader` (`id`, `user_id`, `card_no`, `name`, `email`, `phone`, `max_borrow`, `status`) VALUES
  (1, 3, 'R202600001', 'Zhang San', 'zhangsan@example.com', '13800000000', 5, 1);

-- Sample books ----------------------------------------------------------
INSERT INTO `book`
  (`id`, `isbn`, `title`, `author`, `publisher`, `publish_date`, `category_id`,
   `total_stock`, `available_stock`, `location`, `status`) VALUES
  (101, '978-7-111-12345-6', 'Clean Code',            'Robert C. Martin', 'Prentice Hall', '2008-08-01', 3, 5, 5, 'A2-03-11', 1),
  (102, '978-7-111-54321-9', 'Effective Java',        'Joshua Bloch',     'Addison-Wesley', '2018-01-06', 3, 3, 3, 'A2-03-12', 1),
  (103, '978-7-115-42802-8', 'Designing Data-Intensive Applications',
                                                      'Martin Kleppmann', 'O Reilly',      '2017-03-16', 4, 4, 4, 'B1-01-05', 1);

-- =====================================================================
-- Reference queries used by the application
-- =====================================================================
-- Search catalogue (GET /books):
--   SELECT * FROM book
--    WHERE status = 1
--      AND (title LIKE ? OR author LIKE ? OR isbn LIKE ? OR publisher LIKE ?)
--    ORDER BY created_at DESC LIMIT ?, ?;
--
-- Borrow with row lock (POST /borrows, inside a transaction):
--   SELECT id, available_stock, version FROM book WHERE id = ? FOR UPDATE;
--   UPDATE book SET available_stock = available_stock - 1, version = version + 1
--    WHERE id = ? AND available_stock > 0;
--   INSERT INTO borrow_record (reader_id, book_id, borrow_date, due_date, status)
--        VALUES (?, ?, NOW(), DATE_ADD(NOW(), INTERVAL ? DAY), 'BORROWED');
--
-- Overdue detection (daily job):
--   UPDATE borrow_record SET status = 'OVERDUE'
--    WHERE status = 'BORROWED' AND due_date < NOW();
-- =====================================================================

-- ============================================================
-- Digital Wallet Database Schema
-- Tech Stack: MySQL 8 | Spring Boot 3.3 | Java 21
-- ============================================================

CREATE DATABASE IF NOT EXISTS digital_wallet
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE digital_wallet;

-- ============================================================
-- Table: accounts
-- ============================================================
CREATE TABLE IF NOT EXISTS accounts (
    id             BIGINT          NOT NULL AUTO_INCREMENT,
    owner_name     VARCHAR(100)    NOT NULL,
    account_number VARCHAR(20)     NOT NULL,
    balance        DECIMAL(19, 4)  NOT NULL DEFAULT 0.0000,
    created_at     DATETIME        NOT NULL,
    updated_at     DATETIME,
    version        BIGINT          NOT NULL DEFAULT 0,

    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT uk_account_number UNIQUE (account_number),
    CONSTRAINT chk_balance_non_negative CHECK (balance >= 0)
);

-- ============================================================
-- Table: transactions
-- ============================================================
CREATE TABLE IF NOT EXISTS transactions (
    id                BIGINT          NOT NULL AUTO_INCREMENT,
    source_account_id BIGINT          NULL,
    target_account_id BIGINT          NULL,
    amount            DECIMAL(19, 4)  NOT NULL,
    type              ENUM('DEPOSIT', 'WITHDRAWAL', 'TRANSFER') NOT NULL,
    status            ENUM('SUCCESS', 'FAILED')               NOT NULL,
    description       VARCHAR(255)    NULL,
    created_at        DATETIME        NOT NULL,

    CONSTRAINT pk_transactions PRIMARY KEY (id),
    CONSTRAINT chk_amount_positive CHECK (amount > 0),
    CONSTRAINT fk_tx_source FOREIGN KEY (source_account_id)
        REFERENCES accounts (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_tx_target FOREIGN KEY (target_account_id)
        REFERENCES accounts (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

-- ============================================================
-- Indexes
-- ============================================================

-- Fast history lookup by source account
CREATE INDEX idx_tx_source ON transactions (source_account_id);

-- Fast history lookup by target account
CREATE INDEX idx_tx_target ON transactions (target_account_id);

-- Sort by newest transaction first
CREATE INDEX idx_tx_created ON transactions (created_at DESC);

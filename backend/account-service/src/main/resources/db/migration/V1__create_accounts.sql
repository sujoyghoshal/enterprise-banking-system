CREATE TABLE accounts (
    id              CHAR(36)       NOT NULL,
    account_number  VARCHAR(20)    NOT NULL,
    customer_id     CHAR(36)       NOT NULL,   -- user id from auth-service (no cross-service foreign key)
    holder_name     VARCHAR(100)   NOT NULL,
    account_type    VARCHAR(20)    NOT NULL,
    status          VARCHAR(20)    NOT NULL,
    currency        CHAR(3)        NOT NULL,
    balance         DECIMAL(19, 4) NOT NULL DEFAULT 0,
    nickname        VARCHAR(50)    NULL,
    status_reason   VARCHAR(255)   NULL,
    approved_at     DATETIME(6)    NULL,
    approved_by     CHAR(36)       NULL,
    created_at      DATETIME(6)    NOT NULL,
    updated_at      DATETIME(6)    NOT NULL,
    version         BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT uk_accounts_number UNIQUE (account_number),
    CONSTRAINT ck_accounts_type CHECK (account_type IN ('SAVINGS', 'CURRENT')),
    CONSTRAINT ck_accounts_status CHECK (status IN ('PENDING_APPROVAL', 'ACTIVE', 'INACTIVE', 'REJECTED')),
    CONSTRAINT ck_accounts_balance_non_negative CHECK (balance >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_accounts_customer ON accounts (customer_id, created_at);
CREATE INDEX ix_accounts_status ON accounts (status, created_at);

CREATE TABLE account_status_history (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    account_id   CHAR(36)     NOT NULL,
    from_status  VARCHAR(20)  NULL,
    to_status    VARCHAR(20)  NOT NULL,
    changed_by   CHAR(36)     NOT NULL,
    reason       VARCHAR(255) NULL,
    changed_at   DATETIME(6)  NOT NULL,
    CONSTRAINT pk_account_status_history PRIMARY KEY (id),
    CONSTRAINT fk_status_history_account FOREIGN KEY (account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_status_history_account ON account_status_history (account_id, changed_at);

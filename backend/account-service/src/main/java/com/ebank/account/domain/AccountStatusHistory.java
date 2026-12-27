package com.ebank.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only audit trail of every status change (who, when, why). */
@Entity
@Table(name = "account_status_history")
public class AccountStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "account_id", nullable = false, length = 36, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20, updatable = false)
    private AccountStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20, updatable = false)
    private AccountStatus toStatus;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "changed_by", nullable = false, length = 36, updatable = false)
    private UUID changedBy;

    @Column(length = 255, updatable = false)
    private String reason;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected AccountStatusHistory() {
    }

    public AccountStatusHistory(UUID accountId, AccountStatus fromStatus, AccountStatus toStatus, UUID changedBy,
                                String reason, Instant changedAt) {
        this.accountId = accountId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.reason = reason;
        this.changedAt = changedAt;
    }

    public Long getId() { return id; }
    public UUID getAccountId() { return accountId; }
    public AccountStatus getFromStatus() { return fromStatus; }
    public AccountStatus getToStatus() { return toStatus; }
    public UUID getChangedBy() { return changedBy; }
    public String getReason() { return reason; }
    public Instant getChangedAt() { return changedAt; }
}

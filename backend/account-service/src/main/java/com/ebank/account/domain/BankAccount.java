package com.ebank.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "accounts")
public class BankAccount {

    public static final String DEFAULT_CURRENCY = "INR";

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_number", nullable = false, unique = true, length = 20, updatable = false)
    private String accountNumber;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "customer_id", nullable = false, length = 36, updatable = false)
    private UUID customerId;

    @Column(name = "holder_name", nullable = false, length = 100)
    private String holderName;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20, updatable = false)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    /** Money is always BigDecimal / DECIMAL(19,4). Phase 2's ledger becomes the source of truth for changes. */
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Column(length = 50)
    private String nickname;

    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "approved_by", length = 36)
    private UUID approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected BankAccount() {
    }

    public BankAccount(String accountNumber, UUID customerId, String holderName, AccountType accountType,
                       String nickname, Instant now) {
        this.id = UUID.randomUUID();
        this.accountNumber = accountNumber;
        this.customerId = customerId;
        this.holderName = holderName;
        this.accountType = accountType;
        this.nickname = nickname;
        this.status = AccountStatus.PENDING_APPROVAL;
        this.currency = DEFAULT_CURRENCY;
        this.balance = BigDecimal.ZERO.setScale(4);
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Caller must have checked {@link AccountStatus#canMoveTo}. */
    public void changeStatus(AccountStatus target, String reason, UUID adminId, Instant now) {
        if (status == AccountStatus.PENDING_APPROVAL && target == AccountStatus.ACTIVE) {
            approvedAt = now;
            approvedBy = adminId;
        }
        status = target;
        statusReason = reason;
        updatedAt = now;
    }

    public boolean isOwnedBy(UUID customer) {
        return customerId.equals(customer);
    }

    public UUID getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public UUID getCustomerId() { return customerId; }
    public String getHolderName() { return holderName; }
    public AccountType getAccountType() { return accountType; }
    public AccountStatus getStatus() { return status; }
    public String getCurrency() { return currency; }
    public BigDecimal getBalance() { return balance; }
    public String getNickname() { return nickname; }
    public String getStatusReason() { return statusReason; }
    public Instant getApprovedAt() { return approvedAt; }
    public UUID getApprovedBy() { return approvedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}

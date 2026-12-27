package com.ebank.account.repository;

import com.ebank.account.domain.AccountStatus;
import com.ebank.account.domain.BankAccount;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BankAccountRepository extends JpaRepository<BankAccount, UUID> {

    List<BankAccount> findByCustomerIdOrderByCreatedAtAsc(UUID customerId);

    boolean existsByAccountNumber(String accountNumber);

    long countByCustomerIdAndStatusIn(UUID customerId, Collection<AccountStatus> statuses);

    @Query("""
            select a from BankAccount a
            where (:status is null or a.status = :status)
              and (:customerId is null or a.customerId = :customerId)
            """)
    Page<BankAccount> search(@Param("status") AccountStatus status, @Param("customerId") UUID customerId, Pageable pageable);
}

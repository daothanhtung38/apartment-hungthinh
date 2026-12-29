package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.SePayWebhookEvent;
import com.hungthinh.hungthinh.models.entities.enums.SePayEventStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface SePayWebhookEventRepository extends JpaRepository<SePayWebhookEvent, UUID> {
    // A database claim serializes concurrent retries, including requests for different invoices.
    // The claim and payment commit or roll back together; no successful acknowledgment before commit.
    @Modifying
    @Query(value = """
            insert into sepay_webhook_events
            (id, create_time, last_modified_time, provider_transaction_id, bank_gateway, account_number,
             sub_account, transfer_type, transfer_amount, transfer_content, reference_code, status)
            values (:#{#event.id}, :#{#event.createTime}, :#{#event.lastModifiedTime}, :#{#event.providerTransactionId},
             :#{#event.bankGateway}, :#{#event.accountNumber}, :#{#event.subAccount}, :#{#event.transferType},
             :#{#event.transferAmount}, :#{#event.transferContent}, :#{#event.referenceCode}, 'RECEIVED')
            on conflict (provider_transaction_id) do nothing
            """, nativeQuery = true)
    int claim(@Param("event") SePayWebhookEvent event);

    Optional<SePayWebhookEvent> findByProviderTransactionId(Long id);
    @EntityGraph(attributePaths = "invoice")
    Page<SePayWebhookEvent> findByStatus(SePayEventStatus status, Pageable pageable);
    @Override
    @EntityGraph(attributePaths = "invoice")
    Page<SePayWebhookEvent> findAll(Pageable pageable);
}

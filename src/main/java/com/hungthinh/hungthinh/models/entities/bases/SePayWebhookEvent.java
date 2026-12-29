package com.hungthinh.hungthinh.models.entities.bases;

import com.hungthinh.hungthinh.models.entities.enums.SePayEventStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Entity
@Table(name = "sepay_webhook_events", indexes = @Index(name = "idx_sepay_event_status_created", columnList = "status,create_time"))
@Getter
@Setter
public class SePayWebhookEvent extends BaseEntity {
    @Column(name = "provider_transaction_id", nullable = false, unique = true)
    private Long providerTransactionId;
    @Column(name = "bank_gateway", nullable = false, length = 100)
    private String bankGateway;
    @Column(name = "account_number", nullable = false, length = 100)
    private String accountNumber;
    @Column(name = "sub_account", length = 100)
    private String subAccount;
    @Column(name = "transfer_type", nullable = false, length = 3)
    private String transferType;
    @Column(name = "transfer_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal transferAmount;
    @Column(name = "transfer_content", length = 4000)
    private String transferContent;
    @Column(name = "reference_code", length = 100)
    private String referenceCode;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SePayEventStatus status;
    @Column(name = "reason", length = 300)
    private String reason;
}

package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;
import com.hungthinh.hungthinh.repositories.InvoiceRepository;
import com.hungthinh.hungthinh.models.entities.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;

@Component @RequiredArgsConstructor
public class InvoiceOverdueJob {
    private final InvoiceRepository invoices;
    private final Clock deviceClock;
    @Scheduled(cron = "${app.invoice.overdue-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    @InvalidateCaches({"financial"})
    public void updateOverdueInvoices() {
        invoices.markOverdue(LocalDate.now(deviceClock), InvoiceStatus.PENDING, InvoiceStatus.OVERDUE);
    }
}

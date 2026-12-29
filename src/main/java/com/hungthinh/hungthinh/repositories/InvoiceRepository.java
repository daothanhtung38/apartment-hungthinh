package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Invoice;
import com.hungthinh.hungthinh.models.entities.enums.InvoiceStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Invoice> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.sepayPaymentCode = :code")
    Optional<Invoice> lockBySepayPaymentCode(@Param("code") String code);
    boolean existsBySepayPaymentCode(String code);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> lockById(@Param("id") UUID id);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.invoiceNumber = :number")
    Optional<Invoice> lockByInvoiceNumber(@Param("number") String number);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Invoice i set i.status = :overdue where i.status = :pending and i.dueDate < :today "
            + "and i.totalAmount > (select coalesce(sum(p.amount), 0) from Payment p where p.invoice = i)")
    int markOverdue(@Param("today") java.time.LocalDate today, @Param("pending") InvoiceStatus pending, @Param("overdue") InvoiceStatus overdue);
    @EntityGraph(attributePaths = {"apartment", "apartment.owner"})
    @Query("""
            select i from Invoice i
            where i.status <> :excludedStatus
              and (:month is null or i.month = :month)
              and (:year is null or i.year = :year)
              and (:block is null or i.apartment.block = :block)
            """)
    List<Invoice> findForFinancialReport(
            @Param("month") Integer month,
            @Param("year") Integer year,
            @Param("block") String block,
            @Param("excludedStatus") InvoiceStatus excludedStatus);

    List<Invoice> findByStatus(InvoiceStatus invoiceStatus);

    List<Invoice> findByApartmentId(UUID apartmentId);

    List<Invoice> findByMonthAndYear(Integer month, Integer year);

    List<Invoice> findByStatusAndMonth(InvoiceStatus invoiceStatus, Integer month);

    List<Invoice> findByStatusAndYear(InvoiceStatus invoiceStatus, Integer year);

    List<Invoice> findByStatusAndMonthAndYear(InvoiceStatus status, Integer month, Integer year);

    Optional<Invoice> findByApartmentIdAndMonthAndYear(UUID apartmentId, Integer month, Integer year);

    List<Invoice> findByApartmentApartmentNumber(String apartmentNumber);

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);
}

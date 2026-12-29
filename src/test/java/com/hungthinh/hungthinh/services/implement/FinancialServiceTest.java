package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Invoice;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.bases.Payment;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.InvoiceStatus;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.repositories.InvoiceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.repositories.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FinancialServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private MaintenanceRepository maintenanceRepository;

    private FinancialService service;

    @BeforeEach
    void setUp() {
        service = new FinancialService(invoiceRepository, paymentRepository, maintenanceRepository, com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
    }

    @Test
    void monthlyReportUsesAllPaymentsAndCompletedMaintenance() {
        Invoice first = invoice("A101", 3, 2026, "1000000", LocalDate.now().minusDays(5));
        first.setManagementFee(new BigDecimal("800000"));
        first.setWaterFee(new BigDecimal("200000"));
        Invoice second = invoice("A102", 3, 2026, "1500000", LocalDate.now().plusDays(5));
        second.setManagementFee(new BigDecimal("1200000"));
        second.setOtherFee(new BigDecimal("300000"));
        stubInvoices(3, 2026, null, first, second);
        when(paymentRepository.findByInvoiceIdIn(anyCollection())).thenReturn(List.of(
                payment(first, "300000"), payment(first, "300000")));
        stubMaintenance(maintenance(LocalDate.of(2026, 3, 15), "200000"));

        var result = service.generateFinancialReport(request(3, 2026, null));
        var report = result.getData();

        assertTrue(result.isStatus());
        assertMoney("2500000", report.getTotalRevenue());
        assertMoney("2000000", report.getManagementFee());
        assertMoney("200000", report.getWaterFee());
        assertMoney("300000", report.getOtherFee());
        assertMoney("0", report.getElectricityFee());
        assertMoney("0", report.getParkingFee());
        assertMoney("1900000", report.getTotalOutstanding());
        assertMoney("200000", report.getMaintenanceExpense());
        assertMoney("200000", report.getTotalExpense());
        assertMoney("2300000", report.getNetProfit());
        assertEquals(2, report.getTotalInvoices());
        assertEquals(0, report.getPaidInvoices());
        assertEquals(2, report.getOutstandingInvoicesCount());
        assertEquals(1, report.getOverdueInvoices());
        assertEquals(2, report.getApartmentDetails().size());
        var detail = report.getApartmentDetails().getFirst();
        assertEquals("A101", detail.getApartmentNumber());
        assertEquals("owner-A101", detail.getOwnerName());
        assertMoney("600000", detail.getPaidAmount());
        assertMoney("400000", detail.getOutstandingAmount());
        assertEquals("OVERDUE", detail.getStatus());
        verify(maintenanceRepository)
                .findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                        MaintenanceStatus.COMPLETED, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1));
    }

    @Test
    void monthlyReportDerivesStatusFromBalanceAndDueDateInsteadOfStoredStatus() {
        Invoice dueToday = invoice("A101", 1, 2026, "100", LocalDate.now());
        dueToday.setStatus(InvoiceStatus.OVERDUE);
        Invoice noDueDate = invoice("A102", 1, 2026, "200", null);
        noDueDate.setStatus(InvoiceStatus.PAID);
        Invoice fullyPaid = invoice("A103", 1, 2026, "300", LocalDate.now().minusDays(1));
        stubInvoices(1, 2026, "A", dueToday, noDueDate, fullyPaid);
        when(paymentRepository.findByInvoiceIdIn(anyCollection()))
                .thenReturn(List.of(payment(fullyPaid, "100"), payment(fullyPaid, "200")));

        var report = service.generateFinancialReport(request(1, 2026, "A")).getData();

        assertEquals(1, report.getPaidInvoices());
        assertEquals(0, report.getOverdueInvoices());
        assertEquals(2, report.getOutstandingInvoicesCount());
        assertEquals(List.of("PENDING", "PENDING", "PAID"), report.getApartmentDetails()
                .stream().map(detail -> detail.getStatus()).toList());
    }

    @Test
    void emptyMonthlyReportHasZeroTotalsAndNormalizesBlankBlock() {
        stubInvoices(2, 2026, null);

        var report = service.generateFinancialReport(request(2, 2026, "  ")).getData();

        assertNull(report.getBlock());
        assertMoney("0", report.getTotalRevenue());
        assertMoney("0", report.getTotalExpense());
        assertMoney("0", report.getNetProfit());
        assertMoney("0", report.getTotalOutstanding());
        assertEquals(0, report.getTotalInvoices());
        assertEquals(0, report.getPaidInvoices());
        assertTrue(report.getApartmentDetails().isEmpty());
        verifyNoInteractions(paymentRepository);
        verify(maintenanceRepository)
                .findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                        MaintenanceStatus.COMPLETED, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1));
    }

    @Test
    void blockReportKeepsUnallocatedExpensesUnknownAndHandlesMissingOwnerAndFees() {
        Invoice invoice = invoice("A101", 12, 2026, "100", null);
        invoice.getApartment().setOwner(null);
        invoice.setWaterFee(null);
        stubInvoices(12, 2026, "A", invoice);

        var report = service.generateFinancialReport(request(12, 2026, " A ")).getData();

        assertEquals("A", report.getBlock());
        assertMoney("0", report.getWaterFee());
        assertNull(report.getMaintenanceExpense());
        assertNull(report.getTotalExpense());
        assertNull(report.getNetProfit());
        assertEquals("", report.getApartmentDetails().getFirst().getOwnerName());
        verify(maintenanceRepository).findNormalizedBlockId("A");
        verifyNoMoreInteractions(maintenanceRepository);
    }

    @Test
    void completedMaintenanceWithoutCostMakesMonthlyExpensesUnknown() {
        stubInvoices(3, 2026, null);
        stubMaintenance(maintenance(LocalDate.of(2026, 3, 1), null));

        var report = service.generateFinancialReport(request(3, 2026, null)).getData();

        assertNull(report.getMaintenanceExpense());
        assertNull(report.getTotalExpense());
        assertNull(report.getNetProfit());
        assertMoney("0", report.getTotalRevenue());
    }

    @Test
    void overpaymentDoesNotOffsetDebtOnAnotherInvoiceInSameApartment() {
        Invoice overpaid = invoice("A101", 3, 2026, "100", null);
        Invoice unpaid = invoice("A101", 3, 2026, "200", LocalDate.now().minusDays(2));
        unpaid.setApartment(overpaid.getApartment());
        stubInvoices(3, 2026, "A", overpaid, unpaid);
        when(paymentRepository.findByInvoiceIdIn(anyCollection())).thenReturn(List.of(payment(overpaid, "500")));

        var report = service.generateFinancialReport(request(3, 2026, "A")).getData();

        assertMoney("200", report.getTotalOutstanding());
        assertEquals(1, report.getPaidInvoices());
        assertEquals(1, report.getApartmentDetails().size());
        var detail = report.getApartmentDetails().getFirst();
        assertMoney("500", detail.getPaidAmount());
        assertMoney("200", detail.getOutstandingAmount());
        assertEquals("OVERDUE", detail.getStatus());
        assertEquals(1, detail.getOverdueInvoicesCount());
    }

    @Test
    void outstandingReportIncludesAllPeriodsAndSortsOldestOverdueFirst() {
        Invoice old = invoice("A101", 1, 2025, "1000", LocalDate.now().minusDays(30));
        Invoice recent = invoice("A102", 2, 2026, "200", LocalDate.now().minusDays(2));
        Invoice dueToday = invoice("A103", 3, 2026, "300", LocalDate.now());
        Invoice noDueDate = invoice("A104", 3, 2026, "400", null);
        Invoice paid = invoice("A105", 3, 2026, "500", LocalDate.now().minusDays(10));
        stubInvoices(null, null, "A", dueToday, noDueDate, paid, recent, old);
        when(paymentRepository.findByInvoiceIdIn(anyCollection())).thenReturn(List.of(
                payment(old, "400"), payment(paid, "500")));

        var result = service.getOutstandingReport(" A ");
        var report = result.getData();

        assertTrue(result.isStatus());
        assertMoney("1500", report.getTotalOutstanding());
        assertEquals(2, report.getTotalOverdueInvoices());
        var details = report.getOutstandingDetails();
        assertEquals(List.of("A101", "A102", "A103", "A104"), details.stream()
                .map(detail -> detail.getApartmentNumber()).toList());
        assertEquals(30L, details.getFirst().getOverdueDays());
        assertEquals(2025, details.getFirst().getYear());
        assertEquals("OVERDUE", details.getFirst().getStatus());
        assertEquals(0L, details.getLast().getOverdueDays());
        assertEquals("PENDING", details.getLast().getStatus());
        verifyNoInteractions(maintenanceRepository);
    }

    @Test
    void emptyOutstandingReportHasZeroTotals() {
        stubInvoices(null, null, null);

        var report = service.getOutstandingReport(null).getData();

        assertMoney("0", report.getTotalOutstanding());
        assertEquals(0, report.getTotalOverdueInvoices());
        assertTrue(report.getOutstandingDetails().isEmpty());
        verifyNoInteractions(paymentRepository, maintenanceRepository);
    }

    @Test
    void yearlyReportAggregatesTwelveMonthsWithOneBatchOfQueries() {
        Invoice january = invoice("A101", 1, 2026, "1000", LocalDate.now().minusDays(1));
        Invoice march = invoice("A102", 3, 2026, "1500", LocalDate.now().minusDays(1));
        stubInvoices(null, 2026, null, january, march);
        when(paymentRepository.findByInvoiceIdIn(anyCollection())).thenReturn(List.of(
                payment(january, "400"), payment(january, "600"), payment(march, "600")));
        stubMaintenance(maintenance(LocalDate.of(2026, 1, 10), "200"),
                maintenance(LocalDate.of(2026, 3, 10), "300"));

        var result = service.getYearlyFinancialReport(2026, null);
        var report = result.getData();

        assertTrue(result.isStatus());
        assertMoney("2500", report.getTotalYearRevenue());
        assertMoney("500", report.getTotalYearExpense());
        assertMoney("2000", report.getTotalYearProfit());
        assertMoney("900", report.getTotalYearOutstanding());
        assertMoney("64.00", report.getYearCollectionRate());
        assertMoney("208.33", report.getAverageMonthlyRevenue());
        assertMoney("41.67", report.getAverageMonthlyExpense());
        assertEquals(2, report.getTotalYearInvoices());
        assertEquals(1, report.getTotalYearPaidInvoices());
        assertEquals(1, report.getTotalYearOverdueInvoices());
        assertEquals("Tháng 3", report.getBestMonth());
        assertEquals("Tháng 1", report.getWorstMonth());
        assertEquals(12, report.getMonthlyDetails().size());
        assertEquals(1, report.getMonthlyDetails().getFirst().getMonth());
        assertEquals(12, report.getMonthlyDetails().getLast().getMonth());
        assertMoney("0", report.getMonthlyDetails().get(1).getRevenue());
        assertMoney("200", report.getMonthlyDetails().getFirst().getExpense());
        verify(invoiceRepository).findForFinancialReport(null, 2026, null, InvoiceStatus.CANCELLED);
        verify(paymentRepository).findByInvoiceIdIn(anyCollection());
        verify(maintenanceRepository)
                .findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                        MaintenanceStatus.COMPLETED, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1));
        verifyNoMoreInteractions(invoiceRepository, paymentRepository, maintenanceRepository);
    }

    @Test
    void yearlyTrendsIgnoreEmptyMonthsAndBreakTiesUsingEarlierMonth() {
        stubInvoices(null, 2026, "A",
                invoice("A101", 5, 2026, "100", null),
                invoice("A102", 2, 2026, "100", null));

        var report = service.getYearlyFinancialReport(2026, " A ").getData();

        assertEquals("Tháng 2", report.getBestMonth());
        assertEquals("Tháng 2", report.getWorstMonth());
        assertEquals("A", report.getBlock());
        assertNull(report.getTotalYearExpense());
        assertNull(report.getTotalYearProfit());
        assertNull(report.getAverageMonthlyExpense());
        assertTrue(report.getMonthlyDetails().stream().allMatch(month -> month.getExpense() == null));
        verify(maintenanceRepository).findNormalizedBlockId("A");
        verifyNoMoreInteractions(maintenanceRepository);
    }

    @Test
    void emptyYearHasTwelveZeroMonthsAndNoTrends() {
        stubInvoices(null, 2026, null);

        var report = service.getYearlyFinancialReport(2026, " ").getData();

        assertNull(report.getBlock());
        assertNull(report.getBestMonth());
        assertNull(report.getWorstMonth());
        assertMoney("0", report.getTotalYearRevenue());
        assertMoney("0", report.getTotalYearExpense());
        assertMoney("0", report.getTotalYearProfit());
        assertMoney("0", report.getYearCollectionRate());
        assertEquals(12, report.getMonthlyDetails().size());
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void unknownMaintenanceCostOnlyAffectsItsMonthAndYearExpenseTotals() {
        stubInvoices(null, 2026, null);
        stubMaintenance(maintenance(LocalDate.of(2026, 3, 1), null),
                maintenance(LocalDate.of(2026, 4, 1), "120"));

        var report = service.getYearlyFinancialReport(2026, null).getData();

        assertNull(report.getMonthlyDetails().get(2).getExpense());
        assertMoney("120", report.getMonthlyDetails().get(3).getExpense());
        assertMoney("0", report.getMonthlyDetails().getFirst().getExpense());
        assertNull(report.getTotalYearExpense());
        assertNull(report.getTotalYearProfit());
        assertNull(report.getAverageMonthlyExpense());
    }

    @Test
    void yearlyCollectionRateCapsOverpaymentsPerInvoice() {
        Invoice overpaid = invoice("A101", 1, 2026, "100", null);
        Invoice unpaid = invoice("A102", 2, 2026, "100", null);
        stubInvoices(null, 2026, "A", overpaid, unpaid);
        when(paymentRepository.findByInvoiceIdIn(anyCollection())).thenReturn(List.of(payment(overpaid, "300")));

        var report = service.getYearlyFinancialReport(2026, "A").getData();

        assertMoney("100", report.getTotalYearOutstanding());
        assertMoney("50.00", report.getYearCollectionRate());
    }

    @Test
    void decemberAtMaximumAllowedYearUsesExclusiveNextYearBoundary() {
        stubInvoices(12, 9999, null);

        service.generateFinancialReport(request(12, 9999, null));

        verify(maintenanceRepository)
                .findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                        MaintenanceStatus.COMPLETED, LocalDate.of(9999, 12, 1), LocalDate.of(10000, 1, 1));
    }

    @Test
    void rejectsNullMonthlyRequest() {
        assertThrows(UserMessageException.class, () -> service.generateFinancialReport(null));
        verifyNoInteractions(invoiceRepository, paymentRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, 13, -1})
    void rejectsInvalidMonth(Integer month) {
        assertThrows(UserMessageException.class,
                () -> service.generateFinancialReport(request(month, 2026, null)));
        verifyNoInteractions(invoiceRepository, paymentRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {2019, 10000})
    void rejectsInvalidYearInBothReports(Integer year) {
        assertThrows(UserMessageException.class,
                () -> service.generateFinancialReport(request(1, year, null)));
        assertThrows(UserMessageException.class, () -> service.getYearlyFinancialReport(year, null));
        verifyNoInteractions(invoiceRepository, paymentRepository, maintenanceRepository);
    }

    private void stubInvoices(Integer month, Integer year, String block, Invoice... invoices) {
        when(invoiceRepository.findForFinancialReport(month, year, block, InvoiceStatus.CANCELLED))
                .thenReturn(List.of(invoices));
    }

    private void stubMaintenance(Maintenance... maintenances) {
        when(maintenanceRepository.findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                eq(MaintenanceStatus.COMPLETED), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(maintenances));
    }

    private FinancialReportRequest request(Integer month, Integer year, String block) {
        return FinancialReportRequest.builder().month(month).year(year).block(block).build();
    }

    private Invoice invoice(String apartmentNumber, int month, int year, String total, LocalDate dueDate) {
        User owner = new User();
        owner.setUsername("owner-" + apartmentNumber);
        Apartment apartment = Apartment.builder()
                .apartmentNumber(apartmentNumber).block("A").floor(1).owner(owner).build();
        apartment.setId(UUID.randomUUID());
        Invoice invoice = new Invoice();
        invoice.setId(UUID.randomUUID());
        invoice.setInvoiceNumber("INV-" + invoice.getId());
        invoice.setApartment(apartment);
        invoice.setMonth(month);
        invoice.setYear(year);
        invoice.setTotalAmount(new BigDecimal(total));
        invoice.setDueDate(dueDate);
        return invoice;
    }

    private Payment payment(Invoice invoice, String amount) {
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setAmount(new BigDecimal(amount));
        return payment;
    }

    private Maintenance maintenance(LocalDate completedDate, String cost) {
        Maintenance maintenance = new Maintenance();
        maintenance.setStatus(MaintenanceStatus.COMPLETED);
        maintenance.setCompletedDate(completedDate);
        maintenance.setCost(cost == null ? null : new BigDecimal(cost));
        return maintenance;
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "Expected " + expected + ", got " + actual);
    }
}

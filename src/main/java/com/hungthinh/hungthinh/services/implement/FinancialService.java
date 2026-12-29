package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.dtos.financial.ApartmentFinancialDetail;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.OutstandingReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.YearlyFinancialReportResponse;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Invoice;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.bases.Payment;
import com.hungthinh.hungthinh.models.entities.enums.InvoiceStatus;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.InvoiceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.repositories.PaymentRepository;
import com.hungthinh.hungthinh.services.interfaces.IFinancialService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reports use the invoice period, not the payment date. Revenue is the billed
 * amount; outstanding balances include all payments recorded at query time.
 * Expenses cover completed maintenance only. A block total remains unknown
 * while the block is unregistered or a completed job has no allocated device.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FinancialService implements IFinancialService {

    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final com.hungthinh.hungthinh.redis.RedisDataCache cache;

    @Override
    public ApiResult<FinancialReportResponse> generateFinancialReport(FinancialReportRequest request) {
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin báo cáo");
        }
        validateYear(request.getYear());
        if (request.getMonth() == null || request.getMonth() < 1 || request.getMonth() > 12) {
            throw new UserMessageException("Tháng phải từ 1 đến 12");
        }

        String block = normalizeBlock(request.getBlock());
        LocalDate today = LocalDate.now();
        LocalDate start = YearMonth.of(request.getYear(), request.getMonth()).atDay(1);
        return ApiResult.success(cache.getOrLoad("financial", cache.key("monthly", request.getYear(), request.getMonth(), block, today),
                FinancialReportResponse.class, cache.financialTtl(), () -> {
            List<Invoice> invoices = invoiceRepository.findForFinancialReport(
                    request.getMonth(), request.getYear(), block, InvoiceStatus.CANCELLED);
            List<InvoiceBalance> balances = calculateBalances(invoices, today);
            UUID blockId = block == null ? null : maintenanceRepository.findNormalizedBlockId(block).orElse(null);
            BigDecimal expense = block != null && blockId == null ? null
                    : expenseForBlock(loadMaintenances(start, start.plusMonths(1)), blockId);

            return buildMonthlyReport(
                    request.getMonth(), request.getYear(), block, balances, expense);
        }), "Lấy báo cáo tài chính tháng thành công");
    }

    @Override
    public ApiResult<OutstandingReportResponse> getOutstandingReport(String block) {
        String normalizedBlock = normalizeBlock(block);
        LocalDate today = LocalDate.now();
        return ApiResult.success(cache.getOrLoad("financial", cache.key("outstanding", normalizedBlock, today),
                OutstandingReportResponse.class, cache.financialTtl(), () -> {
            List<Invoice> invoices = invoiceRepository.findForFinancialReport(
                    null, null, normalizedBlock, InvoiceStatus.CANCELLED);

            List<OutstandingReportResponse.OutstandingDetail> details = calculateBalances(invoices, today)
                    .stream()
                    .filter(balance -> balance.outstandingAmount().signum() > 0)
                    .map(balance -> toOutstandingDetail(balance, today))
                    .sorted(Comparator
                            .comparing(OutstandingReportResponse.OutstandingDetail::getOverdueDays,
                                    Comparator.reverseOrder())
                            .thenComparing(OutstandingReportResponse.OutstandingDetail::getDueDate,
                                    Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(OutstandingReportResponse.OutstandingDetail::getInvoiceNumber))
                    .toList();

            OutstandingReportResponse report = OutstandingReportResponse.builder()
                    .totalOutstanding(sum(details,
                            OutstandingReportResponse.OutstandingDetail::getOutstandingAmount))
                    .totalOverdueInvoices((int) details.stream()
                            .filter(detail -> detail.getOverdueDays() > 0)
                            .count())
                    .outstandingDetails(details)
                    .build();
            return report;
        }), "Lấy báo cáo công nợ thành công");
    }

    @Override
    public ApiResult<YearlyFinancialReportResponse> getYearlyFinancialReport(Integer year, String block) {
        validateYear(year);
        String normalizedBlock = normalizeBlock(block);
        LocalDate today = LocalDate.now();
        return ApiResult.success(cache.getOrLoad("financial", cache.key("yearly", year, normalizedBlock, today),
                YearlyFinancialReportResponse.class, cache.financialTtl(), () -> {
            List<Invoice> invoices = invoiceRepository.findForFinancialReport(
                    null, year, normalizedBlock, InvoiceStatus.CANCELLED);

            // Load the whole year once instead of querying invoices/payments 12 times.
            Map<Integer, List<InvoiceBalance>> balancesByMonth = calculateBalances(invoices, today)
                    .stream()
                    .collect(Collectors.groupingBy(balance -> balance.invoice().getMonth()));
            LocalDate start = LocalDate.of(year, 1, 1);
            UUID blockId = normalizedBlock == null ? null : maintenanceRepository.findNormalizedBlockId(normalizedBlock).orElse(null);
            boolean knownScope = normalizedBlock == null || blockId != null;
            Map<Integer, List<Maintenance>> maintenancesByMonth = knownScope
                    ? loadMaintenances(start, start.plusYears(1)).stream()
                        .collect(Collectors.groupingBy(maintenance -> maintenance.getCompletedDate().getMonthValue()))
                    : Map.of();

            List<FinancialReportResponse> months = new ArrayList<>(12);
            FinancialReportResponse bestMonth = null;
            FinancialReportResponse worstMonth = null;
            for (int month = 1; month <= 12; month++) {
                BigDecimal expense = knownScope
                        ? expenseForBlock(maintenancesByMonth.getOrDefault(month, List.of()), blockId)
                        : null;
                FinancialReportResponse monthly = buildMonthlyReport(month, year, normalizedBlock,
                        balancesByMonth.getOrDefault(month, List.of()), expense);
                months.add(monthly);

                // Empty months do not compete for best/worst. Ties keep the earlier month.
                if (monthly.getTotalInvoices() > 0) {
                    if (bestMonth == null || monthly.getTotalRevenue().compareTo(bestMonth.getTotalRevenue()) > 0) {
                        bestMonth = monthly;
                    }
                    if (worstMonth == null || monthly.getTotalRevenue().compareTo(worstMonth.getTotalRevenue()) < 0) {
                        worstMonth = monthly;
                    }
                }
            }

            BigDecimal revenue = sum(months, FinancialReportResponse::getTotalRevenue);
            BigDecimal outstanding = sum(months, FinancialReportResponse::getTotalOutstanding);
            BigDecimal expense = months.stream().anyMatch(month -> month.getTotalExpense() == null)
                    ? null : sum(months, FinancialReportResponse::getTotalExpense);
            // Outstanding is clamped per invoice, so overpayments on one invoice
            // cannot mask debt on another or push the collection rate above 100%.
            BigDecimal collectionRate = revenue.signum() == 0
                    ? BigDecimal.ZERO.setScale(2)
                    : revenue.subtract(outstanding).multiply(HUNDRED)
                        .divide(revenue, 2, RoundingMode.HALF_UP);

            YearlyFinancialReportResponse report = YearlyFinancialReportResponse.builder()
                    .year(year)
                    .block(normalizedBlock)
                    .totalYearRevenue(revenue)
                    .totalYearExpense(expense)
                    .totalYearProfit(expense == null ? null : revenue.subtract(expense))
                    .totalYearOutstanding(outstanding)
                    .totalYearInvoices(months.stream().mapToInt(FinancialReportResponse::getTotalInvoices).sum())
                    .totalYearPaidInvoices(months.stream().mapToInt(FinancialReportResponse::getPaidInvoices).sum())
                    .totalYearOverdueInvoices(months.stream().mapToInt(FinancialReportResponse::getOverdueInvoices).sum())
                    .yearCollectionRate(collectionRate)
                    .monthlyDetails(months.stream().map(this::toMonthlySummary).toList())
                    .bestMonth(bestMonth == null ? null : "Tháng " + bestMonth.getMonth())
                    .worstMonth(worstMonth == null ? null : "Tháng " + worstMonth.getMonth())
                    .averageMonthlyRevenue(revenue.divide(MONTHS_PER_YEAR, 2, RoundingMode.HALF_UP))
                    .averageMonthlyExpense(expense == null ? null
                            : expense.divide(MONTHS_PER_YEAR, 2, RoundingMode.HALF_UP))
                    .build();
            return report;
        }), "Lấy báo cáo tài chính năm thành công");
    }

    private List<InvoiceBalance> calculateBalances(List<Invoice> invoices, LocalDate today) {
        if (invoices.isEmpty()) {
            return List.of();
        }
        List<UUID> invoiceIds = invoices.stream().map(Invoice::getId).toList();
        Map<UUID, BigDecimal> paidByInvoice = paymentRepository.findByInvoiceIdIn(invoiceIds)
                .stream()
                .collect(Collectors.groupingBy(payment -> payment.getInvoice().getId(),
                        Collectors.reducing(BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)));

        return invoices.stream().map(invoice -> {
            BigDecimal paid = paidByInvoice.getOrDefault(invoice.getId(), BigDecimal.ZERO);
            BigDecimal outstanding = invoice.getTotalAmount().subtract(paid).max(BigDecimal.ZERO);
            boolean overdue = outstanding.signum() > 0
                    && invoice.getDueDate() != null
                    && invoice.getDueDate().isBefore(today);
            return new InvoiceBalance(invoice, paid, outstanding, overdue);
        }).toList();
    }

    private FinancialReportResponse buildMonthlyReport(int month, int year, String block,
            List<InvoiceBalance> balances, BigDecimal expense) {
        BigDecimal revenue = sum(balances, balance -> balance.invoice().getTotalAmount());
        return FinancialReportResponse.builder()
                .month(month)
                .year(year)
                .block(block)
                .totalRevenue(revenue)
                .managementFee(sum(balances, balance -> balance.invoice().getManagementFee()))
                .waterFee(sum(balances, balance -> balance.invoice().getWaterFee()))
                .electricityFee(sum(balances, balance -> balance.invoice().getElectricityFee()))
                .parkingFee(sum(balances, balance -> balance.invoice().getParkingFee()))
                .otherFee(sum(balances, balance -> balance.invoice().getOtherFee()))
                .maintenanceExpense(expense)
                .totalExpense(expense)
                .netProfit(expense == null ? null : revenue.subtract(expense))
                .totalOutstanding(sum(balances, InvoiceBalance::outstandingAmount))
                .outstandingInvoicesCount((int) balances.stream()
                        .filter(balance -> balance.outstandingAmount().signum() > 0).count())
                .totalInvoices(balances.size())
                .paidInvoices((int) balances.stream()
                        .filter(balance -> balance.outstandingAmount().signum() == 0).count())
                .overdueInvoices((int) balances.stream().filter(InvoiceBalance::overdue).count())
                .apartmentDetails(buildApartmentDetails(balances))
                .build();
    }

    private List<ApartmentFinancialDetail> buildApartmentDetails(List<InvoiceBalance> balances) {
        Map<UUID, List<InvoiceBalance>> byApartment = balances.stream()
                .collect(Collectors.groupingBy(balance -> balance.invoice().getApartment().getId()));
        return byApartment.values().stream().map(apartmentBalances -> {
            Apartment apartment = apartmentBalances.getFirst().invoice().getApartment();
            BigDecimal outstanding = sum(apartmentBalances, InvoiceBalance::outstandingAmount);
            int overdue = (int) apartmentBalances.stream().filter(InvoiceBalance::overdue).count();
            InvoiceStatus status = outstanding.signum() == 0 ? InvoiceStatus.PAID
                    : overdue > 0 ? InvoiceStatus.OVERDUE : InvoiceStatus.PENDING;
            return ApartmentFinancialDetail.builder()
                    .apartmentNumber(apartment.getApartmentNumber())
                    .block(apartment.getBlock())
                    .floor(apartment.getFloor())
                    .ownerName(ownerName(apartment))
                    .totalAmount(sum(apartmentBalances, balance -> balance.invoice().getTotalAmount()))
                    .paidAmount(sum(apartmentBalances, InvoiceBalance::paidAmount))
                    .outstandingAmount(outstanding)
                    .status(status.name())
                    .overdueInvoicesCount(overdue)
                    .build();
        }).sorted(Comparator
                .comparing(ApartmentFinancialDetail::getBlock, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ApartmentFinancialDetail::getApartmentNumber))
                .toList();
    }

    private OutstandingReportResponse.OutstandingDetail toOutstandingDetail(
            InvoiceBalance balance, LocalDate today) {
        Invoice invoice = balance.invoice();
        Apartment apartment = invoice.getApartment();
        long overdueDays = balance.overdue()
                ? ChronoUnit.DAYS.between(invoice.getDueDate(), today) : 0L;
        return OutstandingReportResponse.OutstandingDetail.builder()
                .apartmentNumber(apartment.getApartmentNumber())
                .block(apartment.getBlock())
                .ownerName(ownerName(apartment))
                .invoiceNumber(invoice.getInvoiceNumber())
                .month(invoice.getMonth())
                .year(invoice.getYear())
                .totalAmount(invoice.getTotalAmount())
                .outstandingAmount(balance.outstandingAmount())
                .dueDate(invoice.getDueDate())
                .overdueDays(overdueDays)
                .status(balance.overdue() ? InvoiceStatus.OVERDUE.name() : InvoiceStatus.PENDING.name())
                .build();
    }

    private YearlyFinancialReportResponse.MonthlyFinancialSummary toMonthlySummary(
            FinancialReportResponse month) {
        return YearlyFinancialReportResponse.MonthlyFinancialSummary.builder()
                .month(month.getMonth())
                .monthName("Tháng " + month.getMonth())
                .revenue(month.getTotalRevenue())
                .expense(month.getTotalExpense())
                .profit(month.getNetProfit())
                .outstanding(month.getTotalOutstanding())
                .totalInvoices(month.getTotalInvoices())
                .paidInvoices(month.getPaidInvoices())
                .overdueInvoices(month.getOverdueInvoices())
                .build();
    }

    private List<Maintenance> loadMaintenances(LocalDate start, LocalDate end) {
        return maintenanceRepository
                .findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                        MaintenanceStatus.COMPLETED, start, end);
    }

    private BigDecimal sumKnownCosts(List<Maintenance> maintenances) {
        // A completed maintenance with no recorded cost makes the period's
        // expenses unknown; it must not silently count as a zero-cost job.
        return maintenances.stream().anyMatch(maintenance -> maintenance.getCost() == null)
                ? null : sum(maintenances, Maintenance::getCost);
    }

    private BigDecimal expenseForBlock(List<Maintenance> maintenances, UUID blockId) {
        if (blockId == null) return sumKnownCosts(maintenances);
        if (maintenances.stream().anyMatch(m -> m.getAllocatedBlockId() == null)) return null;
        return sumKnownCosts(maintenances.stream().filter(m -> blockId.equals(m.getAllocatedBlockId())).toList());
    }

    private <T> BigDecimal sum(List<T> items, Function<T, BigDecimal> amount) {
        return items.stream().map(amount)
                .map(value -> value == null ? BigDecimal.ZERO : value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String ownerName(Apartment apartment) {
        return apartment.getOwner() == null ? "" : apartment.getOwner().getUsername();
    }

    private String normalizeBlock(String block) {
        return block == null || block.isBlank() ? null : block.trim();
    }

    private void validateYear(Integer year) {
        if (year == null || year < 2020 || year > 9999) {
            throw new UserMessageException("Năm phải từ 2020 đến 9999");
        }
    }

    private record InvoiceBalance(Invoice invoice, BigDecimal paidAmount,
            BigDecimal outstandingAmount, boolean overdue) {
    }
}

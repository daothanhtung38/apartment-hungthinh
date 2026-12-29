package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.SePayProperties;
import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SePayServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-28T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String CODE = "HT1234567890123456";
    private InvoiceRepository invoices;
    private PaymentRepository payments;
    private SePayWebhookEventRepository events;
    private UserRepository users;
    private SePayProperties properties;
    private SePayService service;
    private Invoice invoice;
    private User owner;
    private List<Payment> receipts;
    private Map<Long, SePayWebhookEvent> journal;

    @BeforeEach void setup() {
        invoices = mock(InvoiceRepository.class); payments = mock(PaymentRepository.class);
        events = mock(SePayWebhookEventRepository.class); users = mock(UserRepository.class);
        properties = configured();
        owner = User.builder().username("owner").role(UserRole.RESIDENT).build(); owner.setId(UUID.randomUUID());
        Apartment home = Apartment.builder().apartmentNumber("601").owner(owner).build(); home.setId(UUID.randomUUID());
        invoice = new Invoice(); invoice.setId(UUID.randomUUID()); invoice.setApartment(home); invoice.setInvoiceNumber("HD601");
        invoice.setSepayPaymentCode(CODE); invoice.setTotalAmount(new BigDecimal("100"));
        invoice.setDueDate(LocalDate.of(2027, 1, 1));
        receipts = new ArrayList<>(); journal = new HashMap<>();
        lenient().when(invoices.lockByInvoiceNumber("HD601")).thenReturn(Optional.of(invoice));
        lenient().when(invoices.lockBySepayPaymentCode(anyString())).thenAnswer(call ->
                CODE.equals(call.getArgument(0)) ? Optional.of(invoice) : Optional.empty());
        lenient().when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        lenient().when(payments.totalPaid(invoice.getId())).thenAnswer(call -> receipts.stream()
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        lenient().when(payments.saveAndFlush(any())).thenAnswer(call -> { Payment receipt = call.getArgument(0); receipts.add(receipt); return receipt; });
        lenient().when(events.claim(any())).thenAnswer(call -> {
            SePayWebhookEvent event = call.getArgument(0); event.setStatus(SePayEventStatus.RECEIVED);
            return journal.putIfAbsent(event.getProviderTransactionId(), event) == null ? 1 : 0;
        });
        lenient().when(events.findByProviderTransactionId(anyLong())).thenAnswer(call -> Optional.ofNullable(journal.get(call.getArgument(0))));
        service = new SePayService(invoices, payments, events, new AccessPolicy(users, mock(ResidentRepository.class)), properties, CLOCK);
        authenticate("owner");
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void qrChecksOwnershipAndGeneratesOneStableShortCodeWithoutRecordingMoney() {
        invoice.setSepayPaymentCode(null);
        var first = service.createQr("HD601", new SePayQrRequest(new BigDecimal("40"))).getData();
        var next = service.createQr("HD601", null).getData();
        assertTrue(first.transferContent().matches("HT[0-9]{16}"));
        assertEquals(first.transferContent(), next.transferContent());
        assertEquals(new BigDecimal("100"), next.amount());
        assertTrue(first.qrImageUrl().startsWith("https://vietqr.app/img?acc=123456789&bank=Vietcombank&amount=40&des=HT"));
        assertEquals("SEPAY", first.provider());
        verify(invoices, times(1)).saveAndFlush(invoice);
        verify(payments, never()).saveAndFlush(any());
    }
    @ParameterizedTest @ValueSource(strings = {"0", "-1", "101", "0.50", "1.001", "10000000000000"})
    void invalidQrAmountsDoNotGenerateCodes(String amount) {
        invoice.setSepayPaymentCode(null);
        assertThrows(UserMessageException.class, () -> service.createQr("HD601", new SePayQrRequest(new BigDecimal(amount))));
        assertNull(invoice.getSepayPaymentCode()); verify(invoices, never()).saveAndFlush(any());
    }
    @ParameterizedTest @EnumSource(value = InvoiceStatus.class, names = {"PAID", "CANCELLED"})
    void settledAndCancelledInvoicesRejectQr(InvoiceStatus status) {
        invoice.setStatus(status); assertThrows(UserMessageException.class, () -> service.createQr("HD601", null));
    }
    @Test void anotherResidentCannotGetQrAndResidentsCannotReadReconciliationJournal() {
        User other = User.builder().username("other").role(UserRole.RESIDENT).build(); other.setId(UUID.randomUUID());
        when(users.findByUsername("other")).thenReturn(Optional.of(other)); authenticate("other");
        assertThrows(AccessDeniedException.class, () -> service.createQr("HD601", null));
        assertThrows(AccessDeniedException.class, () -> service.getEvents(null, org.springframework.data.domain.PageRequest.of(0, 10)));
        verify(payments, never()).totalPaid(any());
    }
    @Test void disabledIntegrationCannotGenerateQrAndInvalidEnabledConfigurationFailsStartup() {
        properties.setEnabled(false); assertThrows(UserMessageException.class, () -> service.createQr("HD601", null));
        properties.setEnabled(true); properties.setWebhookApiKey("");
        assertThrows(IllegalStateException.class, properties::validateConfiguration);
    }
    @Test void webhookAccumulatesInstallmentsOnceAndUsesBankTimeWithoutHumanCashier() {
        SecurityContextHolder.clearContext();
        service.receive(request(1, "40"));
        assertEquals(InvoiceStatus.PENDING, invoice.getStatus());
        service.receive(request(1, "40"));
        assertEquals(1, receipts.size());
        service.receive(request(2, "60"));
        assertEquals(InvoiceStatus.PAID, invoice.getStatus()); assertEquals(2, receipts.size());
        assertEquals("SEPAY:1", receipts.getFirst().getTransactionId());
        assertEquals("SP1", receipts.getFirst().getPaymentCode());
        assertNull(receipts.getFirst().getReceivedBy());
        assertEquals(LocalDateTime.of(2026, 12, 28, 10, 30), receipts.getFirst().getPaymentDate());
        assertEquals(PaymentMethod.BANK_TRANSFER, receipts.getFirst().getPaymentMethod());
        assertEquals(SePayEventStatus.APPLIED, journal.get(1L).getStatus());
    }
    @Test void partialPaymentOnOverdueInvoiceStaysOverdue() {
        invoice.setDueDate(LocalDate.of(2026, 12, 1)); service.receive(request(1, "40"));
        assertEquals(InvoiceStatus.OVERDUE, invoice.getStatus());
    }
    @ParameterizedTest @ValueSource(strings = {"bank", "account", "subAccount", "overpaid", "fraction", "paid", "cancelled", "unknown", "ambiguous", "date", "manualReference"})
    void inconsistentIncomingTransactionsAreJournaledForReviewWithoutCredit(String scenario) {
        var builder = request(1, "40").toBuilder();
        switch (scenario) {
            case "bank" -> builder.gateway("TPBank");
            case "account" -> builder.accountNumber("99999999");
            case "subAccount" -> builder.subAccount("SOMEVA");
            case "overpaid" -> builder.transferAmount(new BigDecimal("101"));
            case "fraction" -> builder.transferAmount(new BigDecimal("0.50"));
            case "paid" -> invoice.setStatus(InvoiceStatus.PAID);
            case "cancelled" -> invoice.setStatus(InvoiceStatus.CANCELLED);
            case "unknown" -> builder.code("HT9999999999999999").content("HT9999999999999999");
            case "ambiguous" -> builder.content(CODE + " HT9999999999999999");
            case "date" -> builder.transactionDate("2026-02-31 12:00:00");
            case "manualReference" -> when(payments.existsByTransactionId("BANK-1")).thenReturn(true);
        }
        service.receive(builder.build());
        assertEquals(SePayEventStatus.REVIEW, journal.get(1L).getStatus()); assertTrue(receipts.isEmpty());
    }
    @Test void fallbackParsesOriginalContentWhenSePayCodeIsNull() {
        service.receive(request(1, "40").toBuilder().code(null).content("Bank transfer ht1234567890123456 thank you").build());
        assertEquals(1, receipts.size());
    }
    @Test void outgoingAndUnrelatedTransfersAreIgnoredAndDashboardProbeDoesNotTouchLedger() {
        service.receive(request(0, "40")); verifyNoInteractions(events, payments);
        service.receive(request(1, "40").toBuilder().transferType("out").build());
        service.receive(request(2, "40").toBuilder().code(null).content("unrelated").build());
        assertEquals(SePayEventStatus.IGNORED, journal.get(1L).getStatus());
        assertEquals(SePayEventStatus.IGNORED, journal.get(2L).getStatus()); assertTrue(receipts.isEmpty());
    }
    @Test void storageErrorsPropagateSoWebhookCannotAcknowledgeSuccess() {
        doThrow(new IllegalStateException("database unavailable")).when(payments).saveAndFlush(any());
        assertThrows(IllegalStateException.class, () -> service.receive(request(1, "40")));
        assertNotEquals(SePayEventStatus.APPLIED, journal.get(1L).getStatus());
    }

    public static SePayProperties configured() {
        var config = new SePayProperties(); config.setEnabled(true); config.setBankCode("Vietcombank");
        config.setBankGateway("Vietcombank"); config.setAccountNumber("123456789"); config.setAccountName("TEST BUILDING");
        config.setWebhookApiKey("test-only-sepay-webhook-key-32-characters-minimum"); config.validateConfiguration(); return config;
    }
    public static SePayWebhookRequest request(long id, String amount) {
        return new SePayWebhookRequest(id, "Vietcombank", "2026-12-28 10:30:00", "123456789", CODE, CODE,
                "in", new BigDecimal(amount), null, "BANK-" + id);
    }
    private void authenticate(String username) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(username, "", List.of()));
    }
}

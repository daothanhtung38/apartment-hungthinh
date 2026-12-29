package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.*;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentTransferRequest;
import com.hungthinh.hungthinh.models.dtos.invoice.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BillingAccessTest {
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private UserRepository users;
    private ApartmentRepository apartments;
    private ResidentRepository residents;
    private InvoiceRepository invoices;
    private PaymentRepository payments;
    private ApartmentOwnershipHistoryRepository history;
    private AccessPolicy access;
    private InvoiceService invoiceService;
    private PaymentService paymentService;
    private ResidentService residentService;
    private ApartmentService apartmentService;
    private UserService userService;
    private User owner, outsider, accountant, manager;
    private Apartment home;
    private Resident profile;
    private Invoice invoice;
    private List<Payment> receipts;

    @BeforeEach void setup() {
        users=mock(UserRepository.class); apartments=mock(ApartmentRepository.class); residents=mock(ResidentRepository.class);
        invoices=mock(InvoiceRepository.class); payments=mock(PaymentRepository.class); history=mock(ApartmentOwnershipHistoryRepository.class);
        access=new AccessPolicy(users,residents);
        var mapper=Mappers.getMapper(PaymentMapper.class);
        invoiceService=new InvoiceService(invoices,apartments,payments,mapper,access,CLOCK);
        paymentService=new PaymentService(payments,invoices,apartments,mapper,access,CLOCK);
        residentService=new ResidentService(residents,Mappers.getMapper(ResidentMapper.class),apartments,users,access);
        userService=new UserService(users,mock(org.springframework.security.crypto.password.PasswordEncoder.class),Mappers.getMapper(UserMapper.class),access);
        apartmentService=new ApartmentService(apartments,Mappers.getMapper(ApartmentMapper.class),userService,users,access,residents,history,com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
        owner=account("owner",UserRole.RESIDENT); outsider=account("outsider",UserRole.RESIDENT);
        accountant=account("accountant",UserRole.ACCOUNTANT); manager=account("manager",UserRole.MANAGER);
        home=Apartment.builder().apartmentNumber("A101").floor(1).block("A").owner(owner).build(); home.setId(UUID.randomUUID());
        profile=Resident.builder().fullName("Owner").apartment(home).user(owner).relationship(RelationshipType.OWNER).build(); profile.setId(UUID.randomUUID());
        invoice=new Invoice(); invoice.setId(UUID.randomUUID()); invoice.setInvoiceNumber("HD-A101"); invoice.setApartment(home);
        invoice.setTotalAmount(new BigDecimal("100")); invoice.setManagementFee(new BigDecimal("100")); invoice.setMonth(12); invoice.setYear(2026);
        invoice.setDueDate(LocalDate.now(CLOCK).plusDays(1));
        receipts=new ArrayList<>();
        when(apartments.findById(home.getId())).thenReturn(Optional.of(home));
        when(apartments.lockById(home.getId())).thenReturn(Optional.of(home));
        when(apartments.findByApartmentNumber("A101")).thenReturn(Optional.of(home));
        when(residents.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(residents.findByApartmentId(home.getId())).thenReturn(List.of(profile));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));
        when(invoices.lockById(invoice.getId())).thenReturn(Optional.of(invoice));
        when(invoices.findByInvoiceNumber(invoice.getInvoiceNumber())).thenReturn(Optional.of(invoice));
        when(invoices.lockByInvoiceNumber(invoice.getInvoiceNumber())).thenReturn(Optional.of(invoice));
        when(payments.totalPaid(invoice.getId())).thenAnswer(c -> receipts.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add));
        when(payments.existsByInvoiceId(invoice.getId())).thenAnswer(c -> !receipts.isEmpty());
        when(payments.findByInvoiceId(invoice.getId())).thenAnswer(c -> new ArrayList<>(receipts));
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(c -> { Payment p=c.getArgument(0); p.setId(UUID.randomUUID()); receipts.add(p); return p; });
        when(payments.existsByTransactionId(anyString())).thenAnswer(c -> receipts.stream().anyMatch(p -> Objects.equals(p.getTransactionId(),c.getArgument(0))));
        as(accountant);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private User account(String name, UserRole role) {
        User u=User.builder().username(name).password("hidden").role(role).build(); u.setId(UUID.randomUUID());
        when(users.findByUsername(name)).thenReturn(Optional.of(u)); when(users.findById(u.getId())).thenReturn(Optional.of(u)); return u;
    }
    private void as(User user) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user.getUsername(),null,List.of())); }
    private InvoicePaymentRequest pay(String amount, String transaction) {
        return InvoicePaymentRequest.builder().amount(new BigDecimal(amount)).paymentMethod(transaction==null ? "CASH":"BANK_TRANSFER").transactionId(transaction).build();
    }
    private void record(String amount) { paymentService.processInvoicePayment(invoice.getInvoiceNumber(),pay(amount,null)); }

    @Test void installmentsAccumulateAndAttachAllReceiptFields() {
        record("40"); assertEquals(InvoiceStatus.PENDING,invoice.getStatus());
        record("60"); assertEquals(InvoiceStatus.PAID,invoice.getStatus());
        assertEquals(2,receipts.size());
        for (Payment receipt:receipts) {
            assertSame(invoice,receipt.getInvoice()); assertSame(accountant,receipt.getReceivedBy());
            assertNotNull(receipt.getPaymentCode()); assertEquals(LocalDateTime.now(CLOCK),receipt.getPaymentDate());
        }
        var detail=invoiceService.getInvoice(invoice.getId()).getData();
        assertEquals(0,detail.paidAmount().compareTo(new BigDecimal("100")));
        assertEquals(0,detail.outstandingAmount().signum()); assertEquals(2,detail.payments().size());
        assertEquals("A101",detail.payments().getFirst().getApartmentNumber());
        assertThrows(UserMessageException.class,() -> record("1"));
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","100.01","1.001","10000000000000"})
    void invalidAmountsNeverCreateReceipts(String amount) {
        assertThrows(UserMessageException.class,() -> record(amount)); assertTrue(receipts.isEmpty());
    }
    @Test void overpaymentUsesRemainingRatherThanOriginalTotal() {
        record("40"); assertThrows(UserMessageException.class,() -> record("70")); assertEquals(1,receipts.size());
    }
    @Test void partialPaymentOnOverdueInvoiceStaysOverdueUntilPaid() {
        invoice.setDueDate(LocalDate.now(CLOCK).minusDays(1)); record("40"); assertEquals(InvoiceStatus.OVERDUE,invoice.getStatus());
        record("60"); assertEquals(InvoiceStatus.PAID,invoice.getStatus());
    }
    @Test void transactionIdsCannotBeReusedAndAreRequiredForBankTransfers() {
        paymentService.processInvoicePayment(invoice.getInvoiceNumber(),pay("40","BANK-001"));
        assertThrows(UserMessageException.class,() -> paymentService.processInvoicePayment(invoice.getInvoiceNumber(),pay("40","BANK-001")));
        var request=pay("40",null); request.setPaymentMethod("QR_CODE");
        assertThrows(UserMessageException.class,() -> paymentService.processInvoicePayment(invoice.getInvoiceNumber(),request));
        assertEquals(1,receipts.size());
    }
    @Test void manualReceiptCannotReserveAutomaticSePayTransactionIds() {
        assertThrows(UserMessageException.class, () -> paymentService.processInvoicePayment(invoice.getInvoiceNumber(), pay("40", "SEPAY:123")));
        assertTrue(receipts.isEmpty());
    }
    @Test void cancellationRejectsReceiptsAndBlocksNewPayments() {
        invoiceService.cancelInvoice(invoice.getId()); assertEquals(InvoiceStatus.CANCELLED,invoice.getStatus());
        assertThrows(UserMessageException.class,() -> record("40"));
        assertEquals(0,invoiceService.getInvoice(invoice.getId()).getData().outstandingAmount().signum());
    }
    @Test void invoicesWithReceiptsCannotBeEditedOrCancelled() {
        record("40");
        assertThrows(UserMessageException.class,() -> invoiceService.cancelInvoice(invoice.getId()));
        assertThrows(UserMessageException.class,() -> invoiceService.updateInvoice(invoice.getId(),InvoiceUpdateRequest.builder().managementFee(BigDecimal.ONE).build()));
    }
    @Test void updateSupportsDueDateButCannotForgePaidStatus() {
        invoiceService.updateInvoice(invoice.getId(),InvoiceUpdateRequest.builder().dueDate(LocalDate.now(CLOCK).minusDays(1)).build());
        assertEquals(InvoiceStatus.OVERDUE,invoice.getStatus());
        assertThrows(UserMessageException.class,() -> invoiceService.updateInvoice(invoice.getId(),InvoiceUpdateRequest.builder().status("PAID").build()));
    }
    @ParameterizedTest @ValueSource(strings={"invoice-detail","invoice-apartment","invoice-filter","payment-apartment","payment-invoice","payment-code","resident-detail","resident-apartment","resident-filter","apartment-detail","qr"})
    void otherApartmentIsDeniedForEveryReadEntryPoint(String operation) {
        as(outsider);
        Payment p=new Payment(); p.setInvoice(invoice); when(payments.findByPaymentCode("TT001")).thenReturn(Optional.of(p));
        assertThrows(AccessDeniedException.class,() -> read(operation));
        verify(payments,never()).saveAndFlush(any());
    }
    private void read(String operation) {
        switch(operation) {
            case "invoice-detail" -> invoiceService.getInvoice(invoice.getId());
            case "invoice-apartment" -> invoiceService.getInvoiceByApartment("A101");
            case "invoice-filter" -> invoiceService.searchInvoices(null,null,null,null,home.getId(),PageRequest.of(0,20));
            case "payment-apartment" -> paymentService.getPaymentsByApartment("A101");
            case "payment-invoice" -> paymentService.getPaymentByInvoice(invoice.getInvoiceNumber());
            case "payment-code" -> paymentService.getPaymentByCode("TT001");
            case "resident-detail" -> residentService.getResident(profile.getId());
            case "resident-apartment" -> residentService.getResidentByApartmentId(home.getId());
            case "resident-filter" -> residentService.searchResidents(null,home.getId(),PageRequest.of(0,20));
            case "apartment-detail" -> apartmentService.getApartment(home.getId());
            case "qr" -> paymentService.getVietQr(invoice.getInvoiceNumber(),null);
        }
    }
    @Test void linkedResidentCanReadOwnHomeEvenWithoutOwnership() {
        as(outsider); when(residents.existsByUserIdAndApartmentId(outsider.getId(),home.getId())).thenReturn(true);
        assertDoesNotThrow(() -> invoiceService.getInvoice(invoice.getId()));
        assertDoesNotThrow(() -> residentService.getResident(profile.getId()));
        assertDoesNotThrow(() -> apartmentService.getApartment(home.getId()));
    }
    @ParameterizedTest @EnumSource(value=UserRole.class,names={"RESIDENT","MANAGER","TECHNICIAN"})
    void onlyCashiersCanConfirmPayments(UserRole role) {
        owner.setRole(role); as(owner); assertThrows(AccessDeniedException.class,() -> record("100")); assertTrue(receipts.isEmpty());
    }
    @Test void schedulerUsesVietnamDateAndOnlyPendingToOverdueTransition() {
        new InvoiceOverdueJob(invoices,CLOCK).updateOverdueInvoices();
        verify(invoices).markOverdue(LocalDate.of(2026,12,24),InvoiceStatus.PENDING,InvoiceStatus.OVERDUE);
    }
    @Test void transferRevokesFormerOwnerMembershipAndWritesAudit() {
        as(manager);
        apartmentService.transfer(home.getId(),new ApartmentTransferRequest(outsider.getId()));
        assertSame(outsider,home.getOwner()); assertNull(profile.getUser()); assertEquals(RelationshipType.FORMER_OWNER,profile.getRelationship());
        verify(history).saveAndFlush(argThat(h -> h.getPreviousOwner()==owner && h.getNewOwner()==outsider && h.getChangedBy()==manager));
        as(owner); assertThrows(AccessDeniedException.class,() -> apartmentService.getApartment(home.getId()));
        as(outsider); assertDoesNotThrow(() -> apartmentService.getApartment(home.getId()));
    }
    @Test void transferRejectsStaffAsOwnersAndResidentsCannotTransfer() {
        as(owner); assertThrows(AccessDeniedException.class,() -> apartmentService.transfer(home.getId(),new ApartmentTransferRequest(outsider.getId())));
        as(manager); assertThrows(UserMessageException.class,() -> apartmentService.transfer(home.getId(),new ApartmentTransferRequest(accountant.getId())));
    }
    @Test void qrAmountComesFromOutstandingAndNeverCreatesReceipt() {
        record("40"); as(owner);
        ReflectionTestUtils.setField(paymentService,"qrEnabled",true); ReflectionTestUtils.setField(paymentService,"bankBin","970436");
        ReflectionTestUtils.setField(paymentService,"accountNumber","0123456789"); ReflectionTestUtils.setField(paymentService,"accountName","BAN QUAN LY");
        var qr=paymentService.getVietQr(invoice.getInvoiceNumber(),null).getData();
        assertEquals(0,qr.amount().compareTo(new BigDecimal("60")));
        assertTrue(qr.qrImageUrl().startsWith("https://img.vietqr.io/image/970436-0123456789-compact2.svg?amount=60&"));
        assertTrue(qr.qrImageUrl().contains("accountName=BAN+QUAN+LY")); assertEquals(1,receipts.size());
        assertThrows(UserMessageException.class,() -> paymentService.getVietQr(invoice.getInvoiceNumber(),new BigDecimal("61")));
    }
    @Test void qrIsDisabledUntilConfigured() { as(owner); assertThrows(UserMessageException.class,() -> paymentService.getVietQr(invoice.getInvoiceNumber(),null)); }
    @Test void sortingAndSearchRejectUnsafeFieldsAndEscapeWildcards() {
        assertThrows(UserMessageException.class,() -> QuerySupport.page(PageRequest.of(0,20,Sort.by("password")),"username"));
        assertThrows(UserMessageException.class,() -> QuerySupport.page(PageRequest.of(0,101),"id"));
        assertEquals("%!%!_!!%",QuerySupport.text("%_!"));
        assertNotNull(QuerySupport.page(PageRequest.of(0,20),"id").getSort().getOrderFor("id"));
    }
    @Test void userListsRequireStaffAndNeverSerializePasswords() {
        as(owner); assertThrows(AccessDeniedException.class,() -> userService.getUser(owner.getId()));
        as(manager); var dto=userService.getUser(owner.getId()).getData(); assertEquals("owner",dto.getUsername());
        assertTrue(Arrays.stream(dto.getClass().getDeclaredFields()).noneMatch(field -> field.getName().equals("password")));
    }

    @ParameterizedTest @CsvSource(value={"12,NULL", "NULL,2026"}, nullValues="NULL")
    @SuppressWarnings("unchecked")
    void legacyInvoiceFilterAppliesMonthOrYearIndependently(Integer month, Integer year) {
        when(invoices.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        invoiceService.getInvoiceWithFilter(null, month, year);
        ArgumentCaptor<Specification<Invoice>> captured = ArgumentCaptor.forClass(Specification.class);
        verify(invoices).findAll(captured.capture(), any(Pageable.class));
        verify(invoices, never()).findAll();

        var root = (jakarta.persistence.criteria.Root<Invoice>) mock(jakarta.persistence.criteria.Root.class);
        var query = mock(jakarta.persistence.criteria.CriteriaQuery.class);
        var builder = mock(jakarta.persistence.criteria.CriteriaBuilder.class);
        jakarta.persistence.criteria.Path<Object> field = mock(jakarta.persistence.criteria.Path.class);
        var predicate = mock(jakarta.persistence.criteria.Predicate.class);
        String fieldName = month != null ? "month" : "year";
        Integer expectedValue = month != null ? month : year;
        when(root.get(fieldName)).thenReturn(field);
        when(builder.equal(field, expectedValue)).thenReturn(predicate);
        captured.getValue().toPredicate(root, query, builder);
        verify(builder).and(predicate);
    }
}

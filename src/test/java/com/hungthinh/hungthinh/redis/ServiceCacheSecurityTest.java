package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.mapper.*;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.implement.*;
import com.hungthinh.hungthinh.services.interfaces.IUserService;
import org.junit.jupiter.api.*;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ServiceCacheSecurityTest {
    RedisTestSupport fixture;
    @BeforeEach void setup() { fixture = new RedisTestSupport(); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private User user(String name,UserRole role) {
        User user=User.builder().username(name).role(role).build(); user.setId(UUID.randomUUID()); return user;
    }
    private void as(User user) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user.getUsername(),null,List.of())); }

    @Test void monthlyOutstandingAndYearlyReportsEachReuseTypedCachedData() {
        var invoices=mock(InvoiceRepository.class); var payments=mock(PaymentRepository.class); var maintenance=mock(MaintenanceRepository.class);
        var service=new FinancialService(invoices,payments,maintenance,fixture.cache);
        var request=FinancialReportRequest.builder().month(1).year(2026).build();
        var first=service.generateFinancialReport(request).getData();
        var hit=service.generateFinancialReport(request).getData();
        assertNotSame(first,hit); assertEquals(first.getTotalRevenue(),hit.getTotalRevenue());
        service.getOutstandingReport(null); service.getOutstandingReport(null);
        service.getYearlyFinancialReport(2026,null); service.getYearlyFinancialReport(2026,null);
        verify(invoices).findForFinancialReport(1,2026,null,InvoiceStatus.CANCELLED);
        verify(invoices).findForFinancialReport(null,null,null,InvoiceStatus.CANCELLED);
        verify(invoices).findForFinancialReport(null,2026,null,InvoiceStatus.CANCELLED);
        fixture.cache.invalidateAfterCommit("financial"); service.generateFinancialReport(request);
        verify(invoices,times(2)).findForFinancialReport(1,2026,null,InvoiceStatus.CANCELLED);
    }
    @Test @SuppressWarnings("unchecked")
    void residentApartmentSearchNeverReusesManagementCachedPages() {
        var users=mock(UserRepository.class); var apartments=mock(ApartmentRepository.class); var residents=mock(ResidentRepository.class);
        User manager=user("manager",UserRole.MANAGER), resident=user("resident",UserRole.RESIDENT);
        when(users.findByUsername("manager")).thenReturn(Optional.of(manager)); when(users.findByUsername("resident")).thenReturn(Optional.of(resident));
        Apartment home=Apartment.builder().apartmentNumber("PRIVATE-A101").floor(1).build(); home.setId(UUID.randomUUID());
        when(apartments.findAll(any(Specification.class),any(Pageable.class))).thenReturn(new PageImpl<>(List.of(home))).thenReturn(Page.empty());
        var service=new ApartmentService(apartments,Mappers.getMapper(ApartmentMapper.class),mock(IUserService.class),users,
                new AccessPolicy(users,residents),residents,mock(ApartmentOwnershipHistoryRepository.class),fixture.cache);
        as(manager);
        assertEquals(1,service.searchApartments(null,null,null,null,PageRequest.of(0,20)).getData().content().size());
        assertEquals(1,service.searchApartments(null,null,null,null,PageRequest.of(0,20)).getData().content().size());
        as(resident);
        assertTrue(service.searchApartments(null,null,null,null,PageRequest.of(0,20)).getData().content().isEmpty());
        verify(apartments,times(2)).findAll(any(Specification.class),any(Pageable.class));
    }
    @Test void cachedManagementResultsNeverBypassResidentVotePhasePermissions() {
        var users=mock(UserRepository.class); var votes=mock(VoteRepository.class); var records=mock(VoteRecordRepository.class);
        User manager=user("manager",UserRole.MANAGER), resident=user("resident",UserRole.RESIDENT);
        when(users.findByUsername("manager")).thenReturn(Optional.of(manager)); when(users.findByUsername("resident")).thenReturn(Optional.of(resident));
        Vote vote=new Vote(); vote.setId(UUID.randomUUID()); vote.setTitle("Poll"); vote.setVoteType(VoteType.SINGLE_CHOICE); vote.setStatus(VoteStatus.ACTIVE);
        vote.setStartDate(LocalDateTime.now(fixture.clock).minusHours(1)); vote.setEndDate(LocalDateTime.now(fixture.clock).plusHours(1));
        when(votes.findWithDetailsById(vote.getId())).thenReturn(Optional.of(vote));
        var service=new VoteService(votes,mock(VoteOptionRepository.class),records,mock(ApartmentRepository.class),mock(ResidentRepository.class),
                users,Mappers.getMapper(VoteMapper.class),fixture.clock,fixture.cache);
        as(manager); service.getResults(vote.getId()); service.getResults(vote.getId());
        verify(records).countByVoteId(vote.getId());
        as(resident); assertThrows(AccessDeniedException.class,() -> service.getResults(vote.getId()));
        vote.setStatus(VoteStatus.COMPLETED);
        assertEquals(VoteStatus.COMPLETED,service.getResults(vote.getId()).getData().status());
        verify(records,times(2)).countByVoteId(vote.getId());
    }
}

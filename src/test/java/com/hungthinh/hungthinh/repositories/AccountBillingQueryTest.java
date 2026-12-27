package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.mapper.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.services.implement.*;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.*;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountBillingQueryTest {
    static StandardServiceRegistry registry;
    static SessionFactoryImplementor factory;
    @BeforeAll static void init() {
        registry=new StandardServiceRegistryBuilder().applySetting("hibernate.dialect","org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access",false).applySetting("hibernate.hbm2ddl.auto","none").build();
        factory=new MetadataSources(registry).addAnnotatedClass(User.class).addAnnotatedClass(Apartment.class).addAnnotatedClass(Resident.class)
                .addAnnotatedClass(Invoice.class).addAnnotatedClass(Payment.class).addAnnotatedClass(AuthSession.class)
                .addAnnotatedClass(PasswordResetToken.class).addAnnotatedClass(ApartmentOwnershipHistory.class)
                .buildMetadata().buildSessionFactory().unwrap(SessionFactoryImplementor.class);
    }
    @AfterAll static void close() { if(factory!=null) factory.close(); if(registry!=null) StandardServiceRegistryBuilder.destroy(registry); }

    @ParameterizedTest @ValueSource(classes={UserRepository.class,ApartmentRepository.class,ResidentRepository.class,InvoiceRepository.class,
            PaymentRepository.class,AuthSessionRepository.class,PasswordResetTokenRepository.class})
    void allDeclaredHqlQueriesValidateIncludingOverdueMutation(Class<?> repository) {
        for(var method:repository.getDeclaredMethods()) {
            Query query=method.getAnnotation(Query.class);
            if(query!=null) assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.value(),null),method.getName());
        }
    }

    @ParameterizedTest @CsvSource({"RESIDENT,true","RESIDENT,false","MANAGER,true","MANAGER,false"})
    void scopedAndFilteredPagesProduceValidHibernateCriteria(UserRole role, boolean filters) {
        User actor=User.builder().username("actor").role(role).build(); actor.setId(UUID.randomUUID());
        AccessPolicy access=mock(AccessPolicy.class); when(access.requireRoles(any(UserRole[].class))).thenReturn(actor);
        var users=mock(UserRepository.class); var apartments=mock(ApartmentRepository.class); var residents=mock(ResidentRepository.class);
        var invoices=mock(InvoiceRepository.class); var payments=mock(PaymentRepository.class);
        when(apartments.findAll(any(Specification.class),any(Pageable.class))).thenReturn(Page.empty());
        when(residents.findAll(any(Specification.class),any(Pageable.class))).thenReturn(Page.empty());
        when(invoices.findAll(any(Specification.class),any(Pageable.class))).thenReturn(Page.empty());
        var userService=mock(com.hungthinh.hungthinh.services.interfaces.IUserService.class);
        var homes=new ApartmentService(apartments,Mappers.getMapper(ApartmentMapper.class),userService,users,access,residents,mock(ApartmentOwnershipHistoryRepository.class),com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
        var occupants=new ResidentService(residents,Mappers.getMapper(ResidentMapper.class),apartments,users,access);
        var bills=new InvoiceService(invoices,apartments,payments,Mappers.getMapper(PaymentMapper.class),access,Clock.systemUTC());
        Pageable page=PageRequest.of(1,10,Sort.by("createTime")); String q=filters ? "A_10%" : null;
        homes.searchApartments(q,filters ? "A":null,filters ? 1:null,filters ? ApartmentStarus.OCCUPIED:null,page);
        occupants.searchResidents(q,null,page);
        bills.searchInvoices(q,filters ? "OVERDUE":null,filters ? 12:null,filters ? 2026:null,null,page);
        validate(apartments,Apartment.class); validate(residents,Resident.class); validate(invoices,Invoice.class);
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private <T> void validate(org.springframework.data.jpa.repository.JpaSpecificationExecutor<T> repository, Class<T> type) {
        ArgumentCaptor<Specification<T>> spec=ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> page=ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(spec.capture(),page.capture());
        assertEquals(1,page.getValue().getPageNumber()); assertEquals(10,page.getValue().getPageSize());
        assertNotNull(page.getValue().getSort().getOrderFor("id"));
        try(var session=factory.openSession()) {
            var cb=factory.getCriteriaBuilder(); var query=cb.createQuery(type); var root=query.from(type);
            query.select(root).where(spec.getValue().toPredicate(root,query,cb));
            assertDoesNotThrow(() -> session.createQuery(query));
        }
    }
}

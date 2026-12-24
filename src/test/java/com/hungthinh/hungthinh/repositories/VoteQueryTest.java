package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoteQueryTest {
    private static StandardServiceRegistry registry;
    private static SessionFactoryImplementor sessionFactory;
    private static Metadata metadata;

    @BeforeAll
    static void initialize() {
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none").build();
        metadata = new MetadataSources(registry).addAnnotatedClass(Vote.class).addAnnotatedClass(VoteOption.class)
                .addAnnotatedClass(VoteRecord.class).addAnnotatedClass(User.class)
                .addAnnotatedClass(Apartment.class).addAnnotatedClass(Resident.class).buildMetadata();
        sessionFactory = metadata.buildSessionFactory().unwrap(SessionFactoryImplementor.class);
    }

    @AfterAll
    static void close() {
        if (sessionFactory != null) sessionFactory.close();
        if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
    }

    @Test
    void hqlAndAggregateProjectionAreValidForHibernateEntityModel() {
        validate(VoteRepository.class, Vote.class);
        validate(ApartmentRepository.class, Apartment.class);
        for (Method method : VoteRecordRepository.class.getDeclaredMethods()) {
            Query query = method.getAnnotation(Query.class);
            if (query != null) {
                Class<?> result = method.getName().equals("countOptions") ? Object[].class : VoteRecord.class;
                assertDoesNotThrow(() -> sessionFactory.getQueryEngine().getHqlTranslator().translate(query.value(), result), method.getName());
            }
        }
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(VoteStatus.class)
    void effectiveStatusAndDraftVisibilityBuildValidCriteria(VoteStatus status) {
        VoteRepository repository = mock(VoteRepository.class, CALLS_REAL_METHODS);
        repository.search(status, VoteType.SINGLE_CHOICE, false, LocalDateTime.of(2026, 12, 24, 12, 0));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<Vote>> captured = ArgumentCaptor.forClass(Specification.class);
        verify(repository).findAll(captured.capture(), any(Sort.class));
        try (var session = sessionFactory.openSession()) {
            var builder = sessionFactory.getCriteriaBuilder();
            var query = builder.createQuery(Vote.class);
            var root = query.from(Vote.class);
            query.select(root).where(captured.getValue().toPredicate(root, query, builder));
            assertDoesNotThrow(() -> session.createQuery(query));
        }
    }

    @Test
    void mappedDatabaseSchemaHasBothRequiredBallotUniquenessConstraints() {
        var table = metadata.getDatabase().getDefaultNamespace().getTables().stream()
                .filter(candidate -> candidate.getName().equals("vote_records")).findFirst().orElseThrow();
        Set<Set<String>> keys = table.getUniqueKeys().values().stream().map(key -> key.getColumns().stream()
                .map(org.hibernate.mapping.Column::getName).collect(Collectors.toSet())).collect(Collectors.toSet());
        assertTrue(keys.contains(Set.of("vote_id", "voter_id")));
        assertTrue(keys.contains(Set.of("vote_id", "apartment_id")));
        assertTrue(metadata.getDatabase().getDefaultNamespace().getTables().stream()
                .anyMatch(candidate -> candidate.getName().equals("vote_record_options")));
    }

    private void validate(Class<?> repository, Class<?> result) {
        for (Method method : repository.getDeclaredMethods()) {
            Query query = method.getAnnotation(Query.class);
            if (query != null) {
                assertDoesNotThrow(() -> sessionFactory.getQueryEngine().getHqlTranslator().translate(query.value(), result), method.getName());
            }
        }
    }
}

package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Event;
import com.hungthinh.hungthinh.models.entities.bases.User;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EventQueryTest {
    private static StandardServiceRegistry registry;
    private static SessionFactoryImplementor sessionFactory;

    @BeforeAll
    static void initializeHibernate() {
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none").build();
        sessionFactory = new MetadataSources(registry)
                .addAnnotatedClass(Event.class).addAnnotatedClass(User.class)
                .buildMetadata().buildSessionFactory().unwrap(SessionFactoryImplementor.class);
    }

    @AfterAll
    static void closeHibernate() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
        if (registry != null) {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    @Test
    void detailsAndLockQueriesAreValidForActualHibernateModel() {
        for (Method method : EventRepository.class.getDeclaredMethods()) {
            Query query = method.getAnnotation(Query.class);
            if (query != null) {
                assertDoesNotThrow(() -> sessionFactory.getQueryEngine().getHqlTranslator().translate(query.value(), Event.class),
                        method.getName());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"none", "from", "to", "visibility", "all"})
    void dynamicFiltersBuildValidHibernateCriteriaWithoutNullParameterPredicates(String scenario) {
        EventRepository repository = mock(EventRepository.class, CALLS_REAL_METHODS);
        LocalDateTime time = LocalDateTime.of(2026, 12, 24, 8, 0);
        repository.search(scenario.equals("from") || scenario.equals("all") ? time : null,
                scenario.equals("to") || scenario.equals("all") ? time.plusHours(1) : null,
                scenario.equals("visibility") || scenario.equals("all") ? false : null,
                scenario.equals("all") ? "Họp cư dân" : null);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<Event>> captured = ArgumentCaptor.forClass(Specification.class);
        verify(repository).findAll(captured.capture(), any(Sort.class));
        try (var session = sessionFactory.openSession()) {
            var builder = sessionFactory.getCriteriaBuilder();
            var query = builder.createQuery(Event.class);
            var root = query.from(Event.class);
            query.select(root).where(captured.getValue().toPredicate(root, query, builder));
            assertDoesNotThrow(() -> session.createQuery(query));
        }
    }
}

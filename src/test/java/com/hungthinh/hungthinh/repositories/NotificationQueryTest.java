package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.bases.User;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/** Validate actual HQL against Hibernate's entity model without opening database connections. */
class NotificationQueryTest {
    private static StandardServiceRegistry registry;
    private static SessionFactoryImplementor sessionFactory;

    @BeforeAll
    static void initializeHibernate() {
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        sessionFactory = new MetadataSources(registry)
                .addAnnotatedClass(Notification.class)
                .addAnnotatedClass(NotificationRecipient.class)
                .addAnnotatedClass(User.class)
                .addAnnotatedClass(Apartment.class)
                .addAnnotatedClass(Resident.class)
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
    void notificationQueriesValidateRecipientScopeFiltersAndPriorityOrdering() {
        validateQueries(NotificationRepository.class, Notification.class);
    }

    @Test
    void userQueryValidatesOwnerAndExplicitResidencySelection() {
        validateQueries(UserRepository.class, User.class);
    }

    private void validateQueries(Class<?> repository, Class<?> resultType) {
        for (Method method : repository.getDeclaredMethods()) {
            Query query = method.getAnnotation(Query.class);
            if (query != null) {
                assertDoesNotThrow(() -> sessionFactory.getQueryEngine().getHqlTranslator().translate(query.value(), resultType),
                        method.getName());
            }
        }
    }
}

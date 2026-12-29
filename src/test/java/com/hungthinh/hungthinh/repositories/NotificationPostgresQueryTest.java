package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_NOTIFICATION_POSTGRES_TESTS", matches = "true")
class NotificationPostgresQueryTest {
    @Test void inboxHandlesEmptyDateFiltersAndPreservesRecipientIsolationAndPriorityOrder() throws Exception {
        String url = System.getenv("NOTIFICATION_TEST_JDBC_URL");
        String user = System.getenv("NOTIFICATION_TEST_JDBC_USERNAME");
        String password = System.getenv("NOTIFICATION_TEST_JDBC_PASSWORD");
        assertNotNull(url, "NOTIFICATION_TEST_JDBC_URL must be configured");
        String schema = "notification_query_test_" + UUID.randomUUID().toString().replace("-", "");
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        StandardServiceRegistry registry = null;
        SessionFactory factory = null;
        try (var connection = DriverManager.getConnection(url, user, password)) {
            try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
            try {
                String scoped = url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
                registry = new StandardServiceRegistryBuilder().applySetting("hibernate.connection.url", scoped)
                        .applySetting("hibernate.connection.username", user)
                        .applySetting("hibernate.connection.password", password)
                        .applySetting("hibernate.hbm2ddl.auto", "create").applySetting("hibernate.show_sql", false).build();
                factory = new MetadataSources(registry).addAnnotatedClass(User.class)
                        .addAnnotatedClass(Notification.class).addAnnotatedClass(NotificationRecipient.class)
                        .buildMetadata().buildSessionFactory();
                try (var session = factory.openSession()) {
                    var transaction = session.beginTransaction();
                    User admin = account("test_admin", UserRole.ADMIN);
                    User first = account("test_resident_a", UserRole.RESIDENT);
                    User second = account("test_resident_b", UserRole.RESIDENT);
                    session.persist(admin); session.persist(first); session.persist(second);
                    Notification urgent = notice(admin, "Urgent A", Priority.URGENT, "2026-12-01T08:00:00", TargetType.BLOCK);
                    Notification recent = notice(admin, "Recent A", Priority.NORMAL, "2026-12-28T08:00:00", TargetType.ALL);
                    Notification privateB = notice(admin, "Private B", Priority.HIGH, "2026-12-27T08:00:00", TargetType.BLOCK);
                    Notification shared = notice(admin, "Shared", Priority.NORMAL, "2026-12-20T08:00:00", TargetType.FLOOR);
                    for (Notification item : List.of(urgent, recent, privateB, shared)) session.persist(item);
                    deliver(session, urgent, first); deliver(session, recent, first);
                    deliver(session, privateB, second); deliver(session, shared, first); deliver(session, shared, second);
                    transaction.commit(); session.clear();
                    var repository = new JpaRepositoryFactory(session).getRepository(NotificationRepository.class);
                    assertIds(repository.search(null, null, null, null), urgent, privateB, recent, shared);
                    assertIds(repository.findDeliveredTo(first.getId(), null, null, null), urgent, recent, shared);
                    assertIds(repository.findDeliveredTo(second.getId(), null, null, null), privateB, shared);
                    assertIds(repository.findDeliveredTo(UUID.randomUUID(), null, null, null));
                    assertThrows(NullPointerException.class, () -> repository.findDeliveredTo(null, null, null, null));
                    assertIds(repository.findDeliveredTo(first.getId(), Priority.URGENT, null, null), urgent);
                    assertIds(repository.findDeliveredTo(first.getId(), Priority.HIGH, null, null));
                    LocalDateTime from = LocalDateTime.parse("2026-12-20T08:00:00");
                    LocalDateTime until = LocalDateTime.parse("2026-12-28T08:00:00");
                    assertIds(repository.findDeliveredTo(first.getId(), null, from, null), recent, shared);
                    assertIds(repository.findDeliveredTo(first.getId(), null, null, until), urgent, shared);
                    assertIds(repository.findDeliveredTo(first.getId(), null, from, until), shared);
                    assertIds(repository.search(TargetType.FLOOR, null, null, null), shared);
                    assertIds(repository.search(null, Priority.HIGH, null, null), privateB);
                    assertIds(repository.search(null, null, from, until), privateB, shared);
                    var recipients = new JpaRepositoryFactory(session).getRepository(NotificationRecipientRepository.class);
                    assertFalse(recipients.existsByNotificationIdAndResidentId(privateB.getId(), first.getId()));
                    assertTrue(recipients.existsByNotificationIdAndResidentId(shared.getId(), first.getId()));

                    // Exercise the actual service and FK cleanup using repositories backed by PostgreSQL.
                    var userRepository = org.mockito.Mockito.mock(UserRepository.class);
                    var apartmentRepository = org.mockito.Mockito.mock(ApartmentRepository.class);
                    org.mockito.Mockito.when(userRepository.findByUsername(admin.getUsername())).thenReturn(java.util.Optional.of(admin));
                    var service = new com.hungthinh.hungthinh.services.implement.NotificationService(repository, recipients,
                            apartmentRepository, userRepository, org.mapstruct.factory.Mappers.getMapper(
                            com.hungthinh.hungthinh.mapper.NotificationMapper.class), java.time.Clock.systemUTC());
                    org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                            org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                                    admin.getUsername(), "", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))));
                    transaction = session.beginTransaction();
                    try {
                        var update = com.hungthinh.hungthinh.models.dtos.notification.NotificationCreateRequest.builder()
                                .title("Edited content").content("Updated text").targetType(TargetType.ALL).priority(Priority.HIGH).build();
                        assertEquals("Edited content", service.updateNotification(recent.getId(), update).getData().getTitle());
                        assertTrue(recipients.existsByNotificationIdAndResidentId(recent.getId(), first.getId()));
                        assertFalse(recipients.existsByNotificationIdAndResidentId(recent.getId(), second.getId()));
                        var nextHome = new com.hungthinh.hungthinh.models.entities.bases.Apartment();
                        nextHome.setId(UUID.randomUUID());
                        org.mockito.Mockito.when(apartmentRepository.findByBlockIgnoreCase("B")).thenReturn(List.of(nextHome));
                        org.mockito.Mockito.when(userRepository.findResidentsInApartments(List.of(nextHome.getId()), UserRole.RESIDENT))
                                .thenReturn(List.of(second));
                        update.setTargetType(TargetType.BLOCK); update.setTargetValue("B");
                        service.updateNotification(recent.getId(), update);
                        assertFalse(recipients.existsByNotificationIdAndResidentId(recent.getId(), first.getId()));
                        assertTrue(recipients.existsByNotificationIdAndResidentId(recent.getId(), second.getId()));
                        assertEquals(recent.getSendTime(), repository.findById(recent.getId()).orElseThrow().getSendTime());
                        service.deleteNotification(recent.getId());
                        transaction.commit(); session.clear();
                        assertFalse(repository.existsById(recent.getId()));
                        assertFalse(recipients.existsByNotificationIdAndResidentId(recent.getId(), second.getId()));
                        assertTrue(repository.existsById(privateB.getId()));
                    } finally {
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        if (transaction.isActive()) transaction.rollback();
                    }
                }
            } finally {
                if (factory != null) factory.close();
                if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
                try (var statement = connection.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
            }
        } finally { TimeZone.setDefault(previous); }
    }
    private static User account(String name, UserRole role) {
        return User.builder().username(name).password("test-only-hash").role(role).build();
    }
    private static Notification notice(User sender, String title, Priority priority, String time, TargetType type) {
        return Notification.builder().sender(sender).title(title).content(title).priority(priority)
                .sendTime(LocalDateTime.parse(time)).targetType(type).build();
    }
    private static void deliver(org.hibernate.Session session, Notification notice, User resident) {
        session.persist(NotificationRecipient.builder().notification(notice).resident(resident).build());
    }
    private static void assertIds(List<Notification> actual, Notification... expected) {
        assertEquals(java.util.Arrays.stream(expected).map(Notification::getId).toList(),
                actual.stream().map(Notification::getId).toList());
    }
}

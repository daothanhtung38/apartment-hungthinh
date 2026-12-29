package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.mapper.FeedbackMapper;
import com.hungthinh.hungthinh.models.dtos.feedback.FeedbackCreateRequest;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.services.implement.FeedbackService;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mapstruct.factory.Mappers;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RUN_FEEDBACK_POSTGRES_TESTS", matches = "true")
class FeedbackPostgresQueryTest {
    @Test
    void submittedFeedbackIsVisibleWithOptionalFiltersAndAuthorAndAssignmentIsolation() throws Exception {
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        try {
            verifySubmissionAndFilters();
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    private void verifySubmissionAndFilters() throws Exception {
        String url = System.getenv("FEEDBACK_TEST_JDBC_URL");
        String username = System.getenv("FEEDBACK_TEST_JDBC_USERNAME");
        String password = System.getenv("FEEDBACK_TEST_JDBC_PASSWORD");
        assertNotNull(url, "FEEDBACK_TEST_JDBC_URL must be configured");
        String schema = "feedback_query_test_" + UUID.randomUUID().toString().replace("-", "");
        StandardServiceRegistry registry = null;
        SessionFactory factory = null;
        try (var connection = DriverManager.getConnection(url, username, password)) {
            try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
            try {
                registry = new StandardServiceRegistryBuilder()
                        .applySetting("hibernate.connection.url", url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema)
                        .applySetting("hibernate.connection.username", username)
                        .applySetting("hibernate.connection.password", password)
                        .applySetting("hibernate.hbm2ddl.auto", "create")
                        .applySetting("hibernate.show_sql", false).build();
                factory = new MetadataSources(registry).addAnnotatedClass(User.class).addAnnotatedClass(Apartment.class)
                        .addAnnotatedClass(Resident.class).addAnnotatedClass(Feedback.class)
                        .buildMetadata().buildSessionFactory();
                try (var session = factory.openSession()) {
                    var transaction = session.beginTransaction();
                    User author = account("author", UserRole.RESIDENT);
                    User other = account("other", UserRole.RESIDENT);
                    User technician = account("technician", UserRole.TECHNICIAN);
                    User manager = account("manager", UserRole.MANAGER);
                    for (User account : List.of(author, other, technician, manager)) session.persist(account);
                    Apartment apartment = Apartment.builder().apartmentNumber("A601").block("A").floor(6).owner(author).build();
                    session.persist(apartment);
                    var repository = new JpaRepositoryFactory(session).getRepository(FeedbackRepository.class);
                    var users = mock(UserRepository.class);
                    for (User account : List.of(author, other, technician, manager)) {
                        when(users.findByUsername(account.getUsername())).thenReturn(Optional.of(account));
                    }
                    var apartments = mock(ApartmentRepository.class);
                    when(apartments.findByApartmentNumber("A601")).thenReturn(Optional.of(apartment));
                    var service = new FeedbackService(repository, apartments, mock(ResidentRepository.class), users,
                            Mappers.getMapper(FeedbackMapper.class));
                    authenticate(author);
                    UUID createdId = service.createFeedback(FeedbackCreateRequest.builder().apartmentNumber("A601")
                            .category(FeedbackCategory.MAINTENANCE).title("Water leak").content("Please inspect the pipe").build()).getData();
                    Feedback assigned = feedback(author, apartment, technician, "Assigned work", "COMPLAINT", FeedbackStatus.IN_PROGRESS);
                    Feedback someoneElse = feedback(other, apartment, null, "Another resident", "OTHER", FeedbackStatus.PENDING);
                    session.persist(assigned); session.persist(someoneElse); session.flush();
                    setTime(session, createdId, "2026-12-28T08:00:00");
                    setTime(session, assigned.getId(), "2026-12-27T08:00:00");
                    setTime(session, someoneElse.getId(), "2026-12-26T08:00:00");
                    transaction.commit(); session.clear();

                    // Empty optional parameters must not produce untyped timestamp/UUID nulls on PostgreSQL.
                    assertIds(repository.search(null, null, null, null, null, null, null), createdId, assigned.getId(), someoneElse.getId());
                    assertIds(repository.search("missing", null, null, null, null, null, null));
                    assertIds(repository.search("A601", "MAINTENANCE", FeedbackStatus.PENDING, author.getId(), null, null, null), createdId);
                    assertIds(repository.search(null, null, null, UUID.randomUUID(), null, null, null));
                    assertIds(repository.search(null, null, null, null, technician.getId(), null, null), assigned.getId());
                    assertIds(repository.search(null, null, null, null, UUID.randomUUID(), null, null));
                    var day = LocalDate.of(2026, 12, 27);
                    assertIds(repository.search(null, null, null, null, null, day.atStartOfDay(), null), createdId, assigned.getId());
                    assertIds(repository.search(null, null, null, null, null, null, day.atStartOfDay()), someoneElse.getId());
                    assertIds(repository.search(null, null, null, null, null, day.atStartOfDay(), day.plusDays(1).atStartOfDay()), assigned.getId());

                    var personal = service.getFeedbacks(null, null, null, null, null, null, null).getData();
                    assertEquals(List.of(createdId, assigned.getId()), personal.stream().map(item -> item.getId()).toList());
                    assertEquals("Water leak", personal.getFirst().getTitle());
                    assertNull(personal.getFirst().getAssignedToId(), "Unassigned submissions must appear in the list");
                    assertEquals("A601", personal.getFirst().getApartmentNumber());
                    assertEquals(FeedbackStatus.PENDING, personal.getFirst().getStatus());
                    assertEquals(createdId, service.getFeedback(createdId).getData().getId());
                    assertThrows(AccessDeniedException.class, () -> service.getFeedbacks(null, null, null, other.getId(), null, null, null));
                    authenticate(other);
                    assertEquals(List.of(someoneElse.getId()), service.getFeedbacks(null, null, null, null, null, null, null)
                            .getData().stream().map(item -> item.getId()).toList());
                    assertThrows(AccessDeniedException.class, () -> service.getFeedback(createdId));
                    authenticate(technician);
                    assertEquals(List.of(assigned.getId()), service.getFeedbacks(null, null, null, null, null, null, null)
                            .getData().stream().map(item -> item.getId()).toList());
                    authenticate(manager);
                    assertEquals(3, service.getFeedbacks(null, null, null, null, null, null, null).getData().size());
                    assertEquals(assigned.getId(), service.getFeedbacks(null, null, null, null, null, day, day).getData().getFirst().getId());
                }
            } finally {
                SecurityContextHolder.clearContext();
                if (factory != null) factory.close();
                if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
                try (var statement = connection.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
            }
        }
    }

    private static User account(String username, UserRole role) {
        return User.builder().username(username).password("test-only").role(role).build();
    }

    private static Feedback feedback(User author, Apartment apartment, User assignee, String title, String category, FeedbackStatus status) {
        Feedback feedback = new Feedback();
        feedback.setResident(author); feedback.setApartment(apartment); feedback.setAssignedTo(assignee);
        feedback.setTitle(title); feedback.setContent(title); feedback.setCategory(category); feedback.setStatus(status);
        return feedback;
    }

    private static void setTime(org.hibernate.Session session, UUID id, String time) {
        session.createNativeMutationQuery("update feedbacks set create_time = :time where id = :id")
                .setParameter("time", LocalDateTime.parse(time)).setParameter("id", id).executeUpdate();
    }

    private static void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), "", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
    }

    private static void assertIds(List<Feedback> actual, UUID... ids) {
        assertEquals(List.of(ids), actual.stream().map(Feedback::getId).toList());
    }
}

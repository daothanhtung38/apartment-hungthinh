package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.AdditionalAnswers;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RUN_SEPAY_POSTGRES_TESTS", matches = "true")
class SePayPostgresIntegrationTest {
    @Test void concurrentDeliveriesAreIdempotentAndFailedTransactionsCanBeRetried() throws Exception {
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        try { runIsolatedScenario(); } finally { TimeZone.setDefault(previous); }
    }

    private void runIsolatedScenario() throws Exception {
        String url = System.getenv("SEPAY_TEST_JDBC_URL");
        assertNotNull(url, "SEPAY_TEST_JDBC_URL must be configured");
        String schema = "sepay_test_" + UUID.randomUUID().toString().replace("-", "");
        StandardServiceRegistry registry = null;
        SessionFactory factory = null;
        try (var connection = DriverManager.getConnection(url, System.getenv("SEPAY_TEST_JDBC_USERNAME"), System.getenv("SEPAY_TEST_JDBC_PASSWORD"))) {
            try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
            try {
                registry = new StandardServiceRegistryBuilder()
                        .applySetting("hibernate.connection.url", url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema)
                        .applySetting("hibernate.connection.username", System.getenv("SEPAY_TEST_JDBC_USERNAME"))
                        .applySetting("hibernate.connection.password", System.getenv("SEPAY_TEST_JDBC_PASSWORD"))
                        .applySetting("hibernate.hbm2ddl.auto", "create").applySetting("hibernate.show_sql", false).build();
                factory = new MetadataSources(registry).addAnnotatedClass(User.class).addAnnotatedClass(Apartment.class)
                        .addAnnotatedClass(Resident.class).addAnnotatedClass(Invoice.class).addAnnotatedClass(Payment.class)
                        .addAnnotatedClass(SePayWebhookEvent.class).buildMetadata().buildSessionFactory();
                connection.setSchema(schema);
                String migration = java.nio.file.Files.readString(java.nio.file.Path.of("docs/sql/sepay-upgrade.sql"));
                try (var statement = connection.createStatement()) {
                    statement.execute(migration);
                    statement.execute(migration); // Production migration is safe to rerun.
                }
                var entityManager = SharedEntityManagerCreator.createSharedEntityManager(factory);
                var repositories = new JpaRepositoryFactory(entityManager);
                var invoices = repositories.getRepository(InvoiceRepository.class);
                var payments = repositories.getRepository(PaymentRepository.class);
                var events = repositories.getRepository(SePayWebhookEventRepository.class);
                var tx = new TransactionTemplate(new JpaTransactionManager(factory));
                tx.setTimeout(20);
                List<UUID> ids = tx.execute(status -> {
                    User owner = User.builder().username("sepay_test_owner").password("test-only").role(UserRole.RESIDENT).build();
                    entityManager.persist(owner);
                    Apartment apartment = Apartment.builder().apartmentNumber("SP601").floor(6).block("SP").owner(owner).build();
                    entityManager.persist(apartment);
                    Invoice first = invoice(apartment, 1, "HT1234567890123456", InvoiceStatus.PENDING);
                    Invoice second = invoice(apartment, 2, "HT2234567890123456", InvoiceStatus.PENDING);
                    Invoice cancelled = invoice(apartment, 3, "HT3234567890123456", InvoiceStatus.CANCELLED);
                    entityManager.persist(first); entityManager.persist(second); entityManager.persist(cancelled);
                    entityManager.flush(); return List.of(first.getId(), second.getId(), cancelled.getId());
                });
                var properties = SePayServiceTest.configured();
                var access = mock(AccessPolicy.class);
                var service = new SePayService(invoices, payments, events, access, properties, Clock.system(ZoneId.of("Asia/Ho_Chi_Minh")));
                // A repeated provider ID cannot create a second payment, including concurrent deliveries.
                runTogether(() -> tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9001, "40"))),
                        () -> tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9001, "40"))));
                assertEquals(1L, tx.<Long>execute(status -> payments.count()));
                assertEquals(1L, tx.<Long>execute(status -> events.count()));
                assertEquals(0, tx.execute(status -> payments.totalPaid(ids.getFirst())).compareTo(new BigDecimal("40")));
                // A replay with changed invoice metadata still cannot credit any other invoice.
                tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9001, "40").toBuilder()
                        .code("HT2234567890123456").content("HT2234567890123456").build()));
                assertEquals(0, tx.execute(status -> payments.totalPaid(ids.get(1))).signum());

                // Two different transfers racing against the same balance cannot over-credit it.
                runTogether(() -> tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9002, "40"))),
                        () -> tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9003, "40"))));
                assertEquals(2L, tx.<Long>execute(status -> payments.count()));
                assertEquals(0, tx.execute(status -> payments.totalPaid(ids.getFirst())).compareTo(new BigDecimal("80")));
                assertEquals(1L, tx.<Long>execute(status -> events.findAll().stream().filter(event -> event.getStatus() == SePayEventStatus.REVIEW).count()));
                tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9004, "20")));
                assertEquals(InvoiceStatus.PAID, tx.execute(status -> invoices.findById(ids.getFirst()).orElseThrow().getStatus()));
                tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9005, "1")));
                assertEquals(3L, tx.<Long>execute(status -> payments.count()));

                // Fail after the real payment INSERT: both the receipt and deduplication claim must roll back.
                PaymentRepository failingPayments = mock(PaymentRepository.class, AdditionalAnswers.delegatesTo(payments));
                doAnswer(call -> { payments.saveAndFlush(call.getArgument(0)); throw new IllegalStateException("test rollback"); })
                        .when(failingPayments).saveAndFlush(org.mockito.ArgumentMatchers.any(Payment.class));
                var failing = new SePayService(invoices, failingPayments, events, access, properties, Clock.systemUTC());
                var retryable = SePayServiceTest.request(9006, "10").toBuilder().code("HT2234567890123456").content("HT2234567890123456").build();
                assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> failing.receive(retryable)));
                assertFalse(tx.<Boolean>execute(status -> events.findByProviderTransactionId(9006L).isPresent()));
                assertEquals(3L, tx.<Long>execute(status -> payments.count()));
                tx.executeWithoutResult(status -> service.receive(retryable));
                assertEquals(4L, tx.<Long>execute(status -> payments.count()));
                assertEquals(SePayEventStatus.APPLIED, tx.execute(status -> events.findByProviderTransactionId(9006L).orElseThrow().getStatus()));
                tx.executeWithoutResult(status -> service.receive(SePayServiceTest.request(9007, "10").toBuilder()
                        .code("HT3234567890123456").content("HT3234567890123456").build()));
                assertEquals(SePayEventStatus.REVIEW, tx.execute(status -> events.findByProviderTransactionId(9007L).orElseThrow().getStatus()));
                assertEquals(4L, tx.<Long>execute(status -> payments.count()));
            } finally {
                if (factory != null) factory.close();
                if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
                try (var statement = connection.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
            }
        }
    }

    private static Invoice invoice(Apartment apartment, int month, String code, InvoiceStatus status) {
        Invoice invoice = new Invoice(); invoice.setApartment(apartment); invoice.setMonth(month); invoice.setYear(2026);
        invoice.setInvoiceNumber("SEPAY-TEST-" + month); invoice.setSepayPaymentCode(code);
        invoice.setTotalAmount(new BigDecimal("100")); invoice.setStatus(status); invoice.setDueDate(LocalDate.of(2099, 1, 1));
        return invoice;
    }

    private static void runTogether(Runnable first, Runnable second) throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> a = executor.submit(() -> { await(start); first.run(); });
            Future<?> b = executor.submit(() -> { await(start); second.run(); });
            start.countDown(); a.get(25, TimeUnit.SECONDS); b.get(25, TimeUnit.SECONDS);
        }
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout"); }
        catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IllegalStateException(exception); }
    }
}

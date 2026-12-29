package com.hungthinh.hungthinh.operations;

import static org.junit.jupiter.api.Assertions.*;

import com.hungthinh.hungthinh.HungthinhApplication;
import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.SePayProperties;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "RUN_CV_INTEGRATION_TESTS", matches = "true")
class CvApplicationIntegrationTest {
  private static final String PASSWORD = "Integration-test-only-123!";

  @Test
  void fullApplicationMigratesAndEnforcesBusinessTransactions() throws Exception {
    TimeZone previous = TimeZone.getDefault();
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    String url = System.getenv("CV_TEST_JDBC_URL"),
        user = System.getenv("CV_TEST_JDBC_USERNAME"),
        password = System.getenv("CV_TEST_JDBC_PASSWORD");
    assertNotNull(url, "CV_TEST_JDBC_URL is required");
    String schema = "cv_test_" + UUID.randomUUID().toString().replace("-", "");
    try (var connection = DriverManager.getConnection(url, user, password)) {
      try (var statement = connection.createStatement()) {
        statement.execute("create schema " + schema);
      }
      try (var context =
          new SpringApplicationBuilder(HungthinhApplication.class)
              .run(
                  "--spring.profiles.active=test",
                  "--spring.config.import=",
                  "--server.port=0",
                  "--jwt.secret=integration-only-jwt-key-at-least-32-bytes",
                  "--spring.datasource.url="
                      + url
                      + (url.contains("?") ? "&" : "?")
                      + "currentSchema="
                      + schema,
                  "--spring.datasource.username=" + user,
                  "--spring.datasource.password=" + password,
                  "--spring.flyway.schemas=" + schema,
                  "--spring.flyway.enabled=true",
                  "--spring.jpa.hibernate.ddl-auto=validate",
                  "--app.redis.enabled=false",
                  "--app.bootstrap-admin.enabled=false",
                  "--app.sepay.enabled=false",
                  "--spring.main.banner-mode=off",
                  "--app.cors.allowed-origins=http://127.0.0.1:18081")) {
        var em =
            SharedEntityManagerCreator.createSharedEntityManager(
                context.getBean(EntityManagerFactory.class));
        var tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        Map<String, UUID> ids =
            tx.execute(
                status -> {
                  Map<String, UUID> result = new HashMap<>();
                  var encoder = context.getBean(PasswordEncoder.class);
                  for (var pair :
                      Map.of(
                              "admin",
                              UserRole.ADMIN,
                              "accountant",
                              UserRole.ACCOUNTANT,
                              "resident-a",
                              UserRole.RESIDENT,
                              "resident-b",
                              UserRole.RESIDENT)
                          .entrySet()) {
                    var account =
                        User.builder()
                            .username(pair.getKey())
                            .password(encoder.encode(PASSWORD))
                            .role(pair.getValue())
                            .build();
                    em.persist(account);
                    result.put(pair.getKey(), account.getId());
                  }
                  for (String name : List.of("resident-a", "resident-b")) {
                    var home =
                        Apartment.builder()
                            .apartmentNumber(name.equals("resident-a") ? "601" : "602")
                            .floor(6)
                            .block("A")
                            .owner(em.find(User.class, result.get(name)))
                            .build();
                    em.persist(home);
                    result.put("apartment-" + name, home.getId());
                  }
                  return result;
                });
        var bookings = context.getBean(BookingService.class);
        as("admin", UserRole.ADMIN);
        UUID amenity =
            bookings.createAmenity(
                new BookingService.AmenityInput("Community room", "Integration fixture"));
        var starts = LocalDate.now().plusDays(2).atTime(10, 0);
        var holds = new ConcurrentLinkedQueue<BookingService.BookingView>();
        var failures = new ConcurrentLinkedQueue<Throwable>();
        try (var pool = Executors.newFixedThreadPool(2)) {
          var gate = new CountDownLatch(1);
          var futures = new ArrayList<Future<?>>();
          for (String name : List.of("resident-a", "resident-b"))
            futures.add(
                pool.submit(
                    () -> {
                      as(name, UserRole.RESIDENT);
                      try {
                        gate.await();
                        holds.add(
                            bookings.hold(
                                new BookingService.HoldInput(
                                    amenity,
                                    ids.get("apartment-" + name),
                                    starts,
                                    starts.plusHours(1),
                                    "request-" + name)));
                      } catch (Throwable e) {
                        failures.add(e);
                      } finally {
                        SecurityContextHolder.clearContext();
                      }
                    }));
          gate.countDown();
          for (var future : futures) future.get(20, TimeUnit.SECONDS);
        }
        assertEquals(1, holds.size());
        assertEquals(1, failures.size());
        assertInstanceOf(UserMessageException.class, failures.peek());
        var held = holds.peek();
        String winner =
            held.apartmentId().equals(ids.get("apartment-resident-a"))
                ? "resident-a"
                : "resident-b";
        as(winner, UserRole.RESIDENT);
        assertEquals(
            held.id(),
            bookings
                .hold(
                    new BookingService.HoldInput(
                        amenity,
                        held.apartmentId(),
                        starts,
                        starts.plusHours(1),
                        "request-" + winner))
                .id());
        assertEquals("CONFIRMED", bookings.transition(held.id(), true).status());
        assertEquals(
            1,
            bookings
                .bookings(org.springframework.data.domain.PageRequest.of(0, 10))
                .totalElements());
        String other = winner.equals("resident-a") ? "resident-b" : "resident-a";
        as(other, UserRole.RESIDENT);
        assertThrows(AccessDeniedException.class, () -> bookings.transition(held.id(), false));
        as(winner, UserRole.RESIDENT);
        bookings.transition(held.id(), false);
        assertEquals(
            0L,
            tx.<Long>execute(
                status ->
                    em.createQuery("select count(s) from AmenitySlot s", Long.class)
                        .getSingleResult()));
        var expiring =
            bookings.hold(
                new BookingService.HoldInput(
                    amenity, held.apartmentId(), starts, starts.plusHours(1), "expires-test"));
        tx.executeWithoutResult(
            status ->
                em.find(BookingModels.Booking.class, expiring.id())
                    .setExpiresAt(LocalDateTime.now().minusMinutes(1)));
        bookings.expire();
        assertEquals(
            "EXPIRED",
            tx.execute(status -> em.find(BookingModels.Booking.class, expiring.id()).getStatus()));
        assertThrows(UserMessageException.class, () -> bookings.transition(expiring.id(), true));

        as("accountant", UserRole.ACCOUNTANT);
        var billing = context.getBean(UtilityBillingService.class);
        var period = LocalDate.now().withDayOfMonth(1);
        for (String type : List.of("WATER", "ELECTRICITY")) {
          billing.tariff(
              new UtilityBillingService.TariffInput(type, period, new BigDecimal("3000")));
          billing.reading(
              new UtilityBillingService.ReadingInput(
                  ids.get("apartment-resident-a"),
                  period,
                  type,
                  BigDecimal.TEN,
                  new BigDecimal("20")));
        }
        UUID invoice = billing.generate(ids.get("apartment-resident-a"), period);
        assertEquals(invoice, billing.generate(ids.get("apartment-resident-a"), period));
        assertEquals(
            0,
            tx.execute(status -> em.find(Invoice.class, invoice).getTotalAmount())
                .compareTo(new BigDecimal("60000")));
        assertTrue(billing.export(invoice).length > 100);
        assertEquals(
            2,
            billing
                .readings(org.springframework.data.domain.PageRequest.of(0, 10))
                .totalElements());

        var settings = context.getBean(SePayProperties.class);
        settings.setBankGateway("Vietcombank");
        settings.setAccountNumber("123456789");
        UUID event =
            tx.execute(
                status -> {
                  var e = new SePayWebhookEvent();
                  e.setProviderTransactionId(123L);
                  e.setBankGateway("Vietcombank");
                  e.setAccountNumber("123456789");
                  e.setTransferType("in");
                  e.setTransferAmount(new BigDecimal("60000"));
                  e.setStatus(SePayEventStatus.REVIEW);
                  e.setReason("Fixture");
                  em.persist(e);
                  return e.getId();
                });
        var reconciliation = context.getBean(ReconciliationService.class);
        var resolution =
            new ReconciliationService.Resolution("APPLY", invoice, "Verified bank transaction");
        try (var pool = Executors.newFixedThreadPool(2)) {
          var gate = new CountDownLatch(1);
          var futures = new ArrayList<Future<?>>();
          for (int i = 0; i < 2; i++)
            futures.add(
                pool.submit(
                    () -> {
                      as("accountant", UserRole.ACCOUNTANT);
                      try {
                        gate.await();
                        reconciliation.resolve(event, resolution);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                      } finally {
                        SecurityContextHolder.clearContext();
                      }
                    }));
          gate.countDown();
          for (var future : futures) future.get(20, TimeUnit.SECONDS);
        }
        assertEquals(
            1L,
            tx.<Long>execute(
                status ->
                    em.createQuery("select count(p) from Payment p", Long.class)
                        .getSingleResult()));
        assertEquals(
            InvoiceStatus.PAID, tx.execute(status -> em.find(Invoice.class, invoice).getStatus()));
        assertTrue(
            tx.<Long>execute(
                    status ->
                        em.createQuery("select count(a) from AuditEntry a", Long.class)
                            .getSingleResult())
                > 0);
        assertFalse(
            tx
                .execute(
                    status ->
                        em.createQuery(
                                "select a.afterValue from AuditEntry a where a.afterValue is not"
                                    + " null",
                                String.class)
                            .getResultList())
                .stream()
                .anyMatch(s -> s.contains(PASSWORD)));

        as("admin", UserRole.ADMIN);
        UUID notification =
            tx.execute(
                status -> {
                  var n =
                      Notification.builder()
                          .title("Read test")
                          .content("Private")
                          .targetType(TargetType.ALL)
                          .sender(em.find(User.class, ids.get("admin")))
                          .build();
                  em.persist(n);
                  em.persist(
                      NotificationRecipient.builder()
                          .notification(n)
                          .resident(em.find(User.class, ids.get("resident-a")))
                          .build());
                  return n.getId();
                });
        var reads = context.getBean(NotificationReadService.class);
        as("resident-b", UserRole.RESIDENT);
        assertThrows(AccessDeniedException.class, () -> reads.read(notification));
        as("resident-a", UserRole.RESIDENT);
        assertEquals(1, reads.unread());
        reads.read(notification);
        reads.read(notification);
        assertEquals(0, reads.unread());
        var search = context.getBean(PagedSearchService.class);
        assertEquals(
            1,
            search
                .search("me", Map.of(), org.springframework.data.domain.PageRequest.of(0, 10))
                .totalElements());
        as("resident-b", UserRole.RESIDENT);
        assertEquals(
            0,
            search
                .search("me", Map.of(), org.springframework.data.domain.PageRequest.of(0, 10))
                .totalElements());

        as("accountant", UserRole.ACCOUNTANT);
        for (String type : List.of("WATER", "ELECTRICITY"))
          billing.reading(
              new UtilityBillingService.ReadingInput(
                  ids.get("apartment-resident-b"), period, type, BigDecimal.ZERO, BigDecimal.TEN));
        UUID manualInvoice = billing.generate(ids.get("apartment-resident-b"), period);
        String manualNumber =
            tx.execute(status -> em.find(Invoice.class, manualInvoice).getInvoiceNumber());
        var cashier =
            context.getBean(com.hungthinh.hungthinh.services.interfaces.IPaymentService.class);
        try (var pool = Executors.newFixedThreadPool(2)) {
          var gate = new CountDownLatch(1);
          var futures = new ArrayList<Future<?>>();
          for (int i = 0; i < 2; i++)
            futures.add(
                pool.submit(
                    () -> {
                      as("accountant", UserRole.ACCOUNTANT);
                      try {
                        gate.await();
                        var input =
                            new com.hungthinh.hungthinh.models.dtos.invoice.InvoicePaymentRequest();
                        input.setAmount(new BigDecimal("30000"));
                        input.setPaymentMethod("CASH");
                        cashier.processInvoicePayment(manualNumber, input);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                      } finally {
                        SecurityContextHolder.clearContext();
                      }
                    }));
          gate.countDown();
          for (var future : futures) future.get(20, TimeUnit.SECONDS);
        }
        assertEquals(
            InvoiceStatus.PAID,
            tx.execute(status -> em.find(Invoice.class, manualInvoice).getStatus()));
        assertEquals(
            2L,
            tx.<Long>execute(
                status ->
                    em.createQuery(
                            "select count(p) from Payment p where p.invoice.id=:id", Long.class)
                        .setParameter("id", manualInvoice)
                        .getSingleResult()));
        assertTrue(
            tx
                .execute(
                    status ->
                        em.createQuery(
                                "select a.afterValue from AuditEntry a where"
                                    + " a.action='PaymentService.processInvoicePayment'",
                                String.class)
                            .getResultList())
                .stream()
                .anyMatch(s -> s.contains("60000")));
        SecurityContextHolder.clearContext();
        settings.setEnabled(true);
        try {
          context
              .getBean(com.hungthinh.hungthinh.services.interfaces.ISePayService.class)
              .receive(
                  com.hungthinh.hungthinh.models.dtos.payment.SePayWebhookRequest.builder()
                      .id(999L)
                      .gateway("Vietcombank")
                      .accountNumber("123456789")
                      .transactionDate("2026-12-01 10:00:00")
                      .transferType("out")
                      .transferAmount(BigDecimal.ONE)
                      .build());
        } finally {
          settings.setEnabled(false);
        }
        assertEquals(
            SePayEventStatus.IGNORED,
            tx.execute(
                status ->
                    em.createQuery(
                            "select e.status from SePayWebhookEvent e where"
                                + " e.providerTransactionId=999",
                            SePayEventStatus.class)
                        .getSingleResult()));
        assertEquals(
            "SYSTEM",
            tx.execute(
                status ->
                    em.createQuery(
                            "select a.actor from AuditEntry a where"
                                + " a.action='SePayService.receive'",
                            String.class)
                        .getSingleResult()));

        verifyFeedbackAndDirectory(context, em, tx, ids, period);

        int port = ((WebServerApplicationContext) context).getWebServer().getPort();
        var client = HttpClient.newHttpClient();
        var spec =
            client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs"))
                    .GET()
                    .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, spec.statusCode());
        assertTrue(spec.body().contains("Bearer Token"));
        var response =
            client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                    .header("Content-Type", "application/json")
                    .header("X-Request-ID", "cv-integration")
                    .POST(
                        HttpRequest.BodyPublishers.ofString(
                            "{\"username\":\"admin\",\"password\":\"" + PASSWORD + "\"}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        var json = context.getBean(JsonMapper.class);
        assertEquals("cv-integration", json.readTree(response.body()).get("traceID").asText());
        assertTrue(json.readTree(response.body()).get("status").asBoolean());
        assertEquals(
            200,
            client
                .send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/swagger-ui/index.html"))
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                .statusCode());
        String token = json.readTree(response.body()).get("data").get("accessToken").asText();
        assertEquals(
            200,
            client
                .send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/operations/audit"))
                        .header("Authorization", "Bearer " + token)
                        .header("Origin", "http://127.0.0.1:18081")
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                .statusCode());
        assertEquals(
            403,
            client
                .send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/operations/audit"))
                        .header("Authorization", "Bearer " + token)
                        .header("Origin", "https://untrusted.invalid")
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                .statusCode());
        assertEquals(
            200,
            client
                .send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/actuator/health/readiness"))
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                .statusCode());
        assertEquals(
            401,
            client
                .send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/actuator/prometheus"))
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                .statusCode());
        var metrics =
            client.send(
                HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/actuator/prometheus"))
                    .header("Authorization", "Bearer " + token)
                    .GET()
                    .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, metrics.statusCode());
        assertTrue(metrics.body().contains("jvm_memory_used_bytes"));
      } finally {
        SecurityContextHolder.clearContext();
        try (var statement = connection.createStatement()) {
          statement.execute("drop schema " + schema + " cascade");
        }
      }
    } finally {
      TimeZone.setDefault(previous);
    }
  }

  private static void as(String name, UserRole role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                name, "", List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
  }

  private void verifyFeedbackAndDirectory(
      org.springframework.context.ConfigurableApplicationContext context,
      EntityManager em,
      TransactionTemplate tx,
      Map<String, UUID> ids,
      LocalDate period) {
    UUID feedback =
        tx.execute(
            status -> {
              var f = new Feedback();
              f.setTitle("Private feedback");
              f.setContent("Water leak");
              f.setCategory("MAINTENANCE");
              f.setApartment(em.find(Apartment.class, ids.get("apartment-resident-a")));
              f.setResident(em.find(User.class, ids.get("resident-a")));
              em.persist(f);
              return f.getId();
            });
    var thread = context.getBean(FeedbackCollaborationService.class);
    as("resident-a", UserRole.RESIDENT);
    thread.comment(feedback, new FeedbackCollaborationService.CommentInput("First comment"));
    as("resident-b", UserRole.RESIDENT);
    assertThrows(AccessDeniedException.class, () -> thread.thread(feedback));
    as("admin", UserRole.ADMIN);
    thread.priority(feedback, new FeedbackCollaborationService.PolicyInput("URGENT"));
    var legacy =
        context.getBean(com.hungthinh.hungthinh.services.interfaces.IFeedbackService.class);
    var answer = new com.hungthinh.hungthinh.models.dtos.feedback.FeedbackResponseRequest();
    answer.setResponse("First answer");
    legacy.updateResponse(feedback, answer);
    answer.setResponse("Second answer");
    legacy.updateResponse(feedback, answer);
    as("resident-a", UserRole.RESIDENT);
    var history = thread.thread(feedback);
    assertEquals("URGENT", history.priority());
    assertEquals(3, history.comments().size());
    assertTrue(history.comments().stream().anyMatch(c -> c.getContent().equals("First answer")));
    assertEquals(
        1,
        context
            .getBean(PagedSearchService.class)
            .search(
                "feedbacks",
                Map.of("q", "Private", "category", "MAINTENANCE"),
                org.springframework.data.domain.PageRequest.of(0, 1))
            .totalElements());
    as("resident-b", UserRole.RESIDENT);
    assertEquals(
        0,
        context
            .getBean(PagedSearchService.class)
            .search("feedbacks", Map.of(), org.springframework.data.domain.PageRequest.of(0, 1))
            .totalElements());
    tx.executeWithoutResult(
        status -> {
          for (boolean visible : List.of(true, false)) {
            var event =
                Event.builder()
                    .title("Cross-month event")
                    .startTime(period.minusDays(1).atTime(20, 0))
                    .endTime(period.atTime(10, 0))
                    .isPublic(visible)
                    .createdBy(em.find(User.class, ids.get("admin")))
                    .build();
            em.persist(event);
          }
        });
    assertEquals(
        1,
        context
            .getBean(PagedSearchService.class)
            .search(
                "events",
                Map.of(
                    "fromTime",
                    period.atStartOfDay().toString(),
                    "toTime",
                    period.plusDays(1).atStartOfDay().toString()),
                org.springframework.data.domain.PageRequest.of(0, 10))
            .totalElements());

    as("admin", UserRole.ADMIN);
    var directory = context.getBean(DirectoryService.class);
    UUID building =
        directory.createBuilding(
            new DirectoryService.BuildingInput("Integration building", "Test address"));
    UUID block = directory.createBlock(new DirectoryService.BlockInput(building, "A", "Block A"));
    UUID device =
        tx.execute(
            status -> {
              var d = new Device();
              d.setDeviceCode("FIXTURE-1");
              d.setDeviceName("Pump");
              d.setInstallationDate(LocalDate.now().minusDays(40));
              d.setMaintenanceCycleDays(30);
              em.persist(d);
              var m = new Maintenance();
              m.setDevice(d);
              m.setStatus(MaintenanceStatus.COMPLETED);
              m.setCompletedDate(LocalDate.now());
              m.setCost(new BigDecimal("10000"));
              em.persist(m);
              return d.getId();
            });
    var request = new com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest();
    request.setMonth(period.getMonthValue());
    request.setYear(period.getYear());
    request.setBlock("A");
    var finance =
        context.getBean(com.hungthinh.hungthinh.services.interfaces.IFinancialService.class);
    assertNull(finance.generateFinancialReport(request).getData().getMaintenanceExpense());
    directory.assignBlock(block, ids.get("apartment-resident-a"), null);
    directory.assignBlock(block, null, device);
    UUID job =
        tx.execute(
            status ->
                em.createQuery("select m.id from Maintenance m where m.device.id=:id", UUID.class)
                    .setParameter("id", device)
                    .getSingleResult());
    assertNull(finance.generateFinancialReport(request).getData().getMaintenanceExpense());
    directory.allocateMaintenance(job, block, "Legacy cost allocation");
    assertEquals(
        0,
        finance
            .generateFinancialReport(request)
            .getData()
            .getMaintenanceExpense()
            .compareTo(new BigDecimal("10000")));
    assertEquals(
        block,
        directory.expenses(period.getYear(), period.getMonthValue()).getFirst().get("blockId"));
    UUID secondBlock =
        directory.createBlock(new DirectoryService.BlockInput(building, "B", "Block B"));
    directory.assignBlock(secondBlock, null, device);
    assertEquals(
        0,
        finance
            .generateFinancialReport(request)
            .getData()
            .getMaintenanceExpense()
            .compareTo(new BigDecimal("10000")));
    var devicePage =
        context
            .getBean(PagedSearchService.class)
            .search(
                "devices",
                Map.of("q", "Pump"),
                org.springframework.data.domain.PageRequest.of(0, 1));
    assertEquals(
        "OVERDUE",
        ((com.hungthinh.hungthinh.models.dtos.device.DeviceGetResponse)
                devicePage.content().getFirst())
            .getMaintenanceState());
  }
}

package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.NotificationMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.NotificationRecipientRepository;
import com.hungthinh.hungthinh.repositories.NotificationRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.implement.NotificationService;
import com.hungthinh.hungthinh.services.interfaces.INotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {NotificationControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(username = "manager", roles = "MANAGER")
class NotificationControllerTest {
    private static final String BASE = "/api/notifications";
    private static final String ALL_BODY = """
            {"title":" Thông báo ","content":" Nội dung ","targetType":"ALL","priority":"URGENT"}
            """;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

    @Autowired private WebApplicationContext context;
    @Autowired private NotificationRepository notifications;
    @Autowired private NotificationRecipientRepository recipients;
    @Autowired private ApartmentRepository apartments;
    @Autowired private UserRepository users;

    private MockMvc mvc;
    private Map<String, User> accounts;
    private List<Apartment> units;
    private Map<UUID, List<User>> occupants;
    private Map<UUID, Notification> sent;
    private Map<UUID, Set<UUID>> delivered;
    private Notification latest;

    @BeforeEach
    void setUp() {
        reset(notifications, recipients, apartments, users);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        accounts = new HashMap<>();
        addAccount("manager", UserRole.MANAGER);
        addAccount("admin", UserRole.ADMIN);
        addAccount("tech", UserRole.TECHNICIAN);
        addAccount("accountant", UserRole.ACCOUNTANT);
        for (String name : List.of("resident-a1", "tenant-a1", "resident-a2", "resident-b1", "new-tenant")) {
            addAccount(name, UserRole.RESIDENT);
        }
        units = List.of(apartment("A101", "A", 1), apartment("A201", "A", 2),
                apartment("B101", "B", 1), apartment("B201", "B", 2));
        occupants = new HashMap<>();
        occupants.put(units.get(0).getId(), new ArrayList<>(List.of(accounts.get("resident-a1"), accounts.get("tenant-a1"))));
        occupants.put(units.get(1).getId(), new ArrayList<>(List.of(accounts.get("resident-a2"), accounts.get("tenant-a1"))));
        occupants.put(units.get(2).getId(), new ArrayList<>(List.of(accounts.get("resident-b1"))));
        occupants.put(units.get(3).getId(), new ArrayList<>());
        when(apartments.findAll()).thenReturn(units);
        when(apartments.findById(any(UUID.class))).thenAnswer(invocation -> units.stream()
                .filter(apartment -> apartment.getId().equals(invocation.getArgument(0))).findFirst());
        when(apartments.findByBlockIgnoreCase(anyString())).thenAnswer(invocation -> units.stream()
                .filter(apartment -> apartment.getBlock().equalsIgnoreCase(invocation.getArgument(0))).toList());
        when(apartments.findByFloor(anyInt())).thenAnswer(invocation -> units.stream()
                .filter(apartment -> apartment.getFloor().equals(invocation.getArgument(0))).toList());
        when(apartments.findByFloorAndBlockIgnoreCase(anyInt(), anyString())).thenAnswer(invocation -> units.stream()
                .filter(apartment -> apartment.getFloor().equals(invocation.getArgument(0))
                        && apartment.getBlock().equalsIgnoreCase(invocation.getArgument(1))).toList());
        when(users.findResidentsInApartments(anyCollection(), eq(UserRole.RESIDENT))).thenAnswer(invocation -> {
            java.util.Collection<UUID> ids = invocation.getArgument(0);
            return ids.stream().flatMap(id -> occupants.getOrDefault(id, List.of()).stream()).toList();
        });
        sent = new HashMap<>();
        delivered = new HashMap<>();
        when(notifications.saveAndFlush(any())).thenAnswer(invocation -> {
            latest = invocation.getArgument(0);
            if (latest.getId() == null) latest.setId(UUID.randomUUID());
            sent.put(latest.getId(), latest);
            return latest;
        });
        when(recipients.saveAll(anyList())).thenAnswer(invocation -> {
            List<NotificationRecipient> rows = invocation.getArgument(0);
            for (NotificationRecipient row : rows) {
                delivered.computeIfAbsent(row.getNotification().getId(), id -> new HashSet<>()).add(row.getResident().getId());
            }
            return rows;
        });
        when(recipients.existsByNotificationIdAndResidentId(any(UUID.class), any(UUID.class)))
                .thenAnswer(invocation -> delivered.getOrDefault(invocation.getArgument(0), Set.of()).contains(invocation.getArgument(1)));
        when(notifications.findWithDetailsById(any(UUID.class)))
                .thenAnswer(invocation -> Optional.ofNullable(sent.get(invocation.getArgument(0))));
        when(notifications.findByIdForUpdate(any(UUID.class)))
                .thenAnswer(invocation -> Optional.ofNullable(sent.get(invocation.getArgument(0))));
        when(recipients.deleteByNotificationId(any(UUID.class))).thenAnswer(invocation -> {
            Set<UUID> removed = delivered.remove(invocation.getArgument(0));
            return removed == null ? 0 : removed.size();
        });
        doAnswer(invocation -> { sent.remove(((Notification) invocation.getArgument(0)).getId()); return null; })
                .when(notifications).delete(any(Notification.class));
        when(notifications.findDeliveredTo(any(UUID.class), any(), any(), any())).thenAnswer(invocation -> sent.values().stream()
                .filter(notification -> delivered.getOrDefault(notification.getId(), Set.of()).contains(invocation.getArgument(0)))
                .filter(notification -> invocation.getArgument(1) == null || notification.getPriority() == invocation.getArgument(1))
                .toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ALL", "BLOCK", "FLOOR", "FLOOR_BLOCK", "APARTMENT"})
    void targetScopesProduceExactlyTheExpectedDistinctRecipients(String scope) throws Exception {
        Set<String> expected = switch (scope) {
            case "ALL" -> Set.of("resident-a1", "tenant-a1", "resident-a2", "resident-b1");
            case "BLOCK" -> Set.of("resident-a1", "tenant-a1", "resident-a2");
            case "FLOOR" -> Set.of("resident-a1", "tenant-a1", "resident-b1");
            case "FLOOR_BLOCK" -> Set.of("resident-a1", "tenant-a1");
            case "APARTMENT" -> Set.of("resident-a2", "tenant-a1");
            default -> throw new IllegalArgumentException(scope);
        };
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body(scope)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.recipientCount").value(expected.size()))
                .andExpect(jsonPath("$.data.sendTime").value("2026-12-24T11:00:00"));
        Set<UUID> expectedIds = expected.stream().map(name -> accounts.get(name).getId()).collect(Collectors.toSet());
        assertEquals(expectedIds, delivered.get(latest.getId()));
        assertEquals("manager", latest.getSender().getUsername());
        assertEquals("Thông báo", latest.getTitle());
    }

    @Test
    void residentCanReadDeliveredContentButNotOtherApartmentMessages() throws Exception {
        sendApartment(units.get(0));
        UUID id = latest.getId();
        mvc.perform(get(BASE + "/me").with(user("resident-a1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].priority").value("NORMAL"))
                .andExpect(jsonPath("$.data[0].senderUsername").value("manager"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist());
        mvc.perform(get(BASE + "/" + id).with(user("resident-a1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").value("Nội dung"));
        mvc.perform(get(BASE + "/" + id).with(user("resident-b1").roles("RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/me").with(user("resident-b1").roles("RESIDENT"))
                        .param("residentId", accounts.get("resident-a1").getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void movingAndRelinkingDoesNotGiveNewResidentsAccessToOldPrivateNotifications() throws Exception {
        sendApartment(units.get(0));
        UUID oldMessage = latest.getId();
        occupants.get(units.get(0).getId()).remove(accounts.get("tenant-a1"));
        occupants.get(units.get(1).getId()).remove(accounts.get("tenant-a1"));
        occupants.get(units.get(2).getId()).add(accounts.get("tenant-a1"));
        occupants.get(units.get(0).getId()).add(accounts.get("new-tenant"));
        mvc.perform(get(BASE + "/me").with(user("tenant-a1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get(BASE + "/me").with(user("new-tenant").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(BASE + "/" + oldMessage).with(user("new-tenant").roles("RESIDENT")))
                .andExpect(status().isForbidden());
        sendApartment(units.get(2));
        mvc.perform(get(BASE + "/me").with(user("tenant-a1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get(BASE + "/me").with(user("resident-a1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void managementCanFilterPublishedNotificationsAndTargetsExposeOnlyScopeMetadata() throws Exception {
        sendApartment(units.get(0));
        mvc.perform(get(BASE + "/" + latest.getId())).andExpect(status().isOk());
        mvc.perform(get(BASE).param("targetType", "BLOCK").param("priority", "HIGH")
                        .param("fromDate", "2026-12-24").param("toDate", "2026-12-24"))
                .andExpect(status().isOk());
        verify(notifications).search(eq(com.hungthinh.hungthinh.models.entities.enums.TargetType.BLOCK),
                eq(com.hungthinh.hungthinh.models.entities.enums.Priority.HIGH),
                eq(java.time.LocalDateTime.of(2026, 12, 24, 0, 0)), eq(java.time.LocalDateTime.of(2026, 12, 25, 0, 0)));
        mvc.perform(get(BASE + "/targets"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].apartmentNumber").value("A101"))
                .andExpect(jsonPath("$.data[0].residentId").doesNotExist());
    }

    @Test
    void emptyOrUnknownTargetScopesDoNotPublish() throws Exception {
        for (String invalid : List.of(
                "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"BLOCK\",\"targetValue\":\"Z\"}",
                "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"FLOOR\",\"targetValue\":\"1\",\"targetBlock\":\"Z\"}",
                "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"APARTMENT\",\"targetValue\":\"" + units.get(3).getId() + "\"}")) {
            mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        }
        assertTrue(sent.isEmpty());
        assertTrue(delivered.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "",
            "{\"title\":\" \",\"content\":\"C\",\"targetType\":\"ALL\"}",
            "{\"title\":\"T\",\"content\":\" \",\"targetType\":\"ALL\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"INVALID\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"ALL\",\"priority\":\"INVALID\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"ALL\",\"targetValue\":\"A\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"BLOCK\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"FLOOR\",\"targetValue\":\"one\"}",
            "{\"title\":\"T\",\"content\":\"C\",\"targetType\":\"APARTMENT\",\"targetValue\":\"A101\"}"})
    void malformedOrInvalidBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        assertTrue(sent.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bad-id", "?priority=INVALID", "?targetType=INVALID", "?fromDate=bad-date",
            "?fromDate=2026-12-25&toDate=2026-12-24"})
    void invalidParametersReturnBadRequest(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
    }

    @ParameterizedTest
    @CsvSource({"admin,ADMIN", "manager,MANAGER"})
    void onlyManagementSendsNotifications(String username, String role) throws Exception {
        mvc.perform(post(BASE).with(user(username).roles(role)).contentType(MediaType.APPLICATION_JSON).content(ALL_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recipientCount").value(4));
        assertEquals(username, latest.getSender().getUsername());
    }

    @ParameterizedTest
    @CsvSource({"resident-a1,RESIDENT,send", "resident-a1,RESIDENT,list", "resident-a1,RESIDENT,targets",
            "tech,TECHNICIAN,send", "tech,TECHNICIAN,list", "tech,TECHNICIAN,targets", "tech,TECHNICIAN,inbox", "tech,TECHNICIAN,detail",
            "accountant,ACCOUNTANT,send", "accountant,ACCOUNTANT,inbox", "accountant,ACCOUNTANT,detail", "manager,MANAGER,inbox"})
    void roleRestrictionsAreEnforced(String username, String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user(username).roles(role))).andExpect(status().isForbidden());
        assertTrue(sent.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"send", "list", "targets", "inbox", "detail"})
    @WithAnonymousUser
    void anonymousRequestsAreRejected(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        assertTrue(sent.isEmpty());
    }

    private void sendApartment(Apartment apartment) throws Exception {
        mvc.perform(post(BASE).with(user("manager").roles("MANAGER")).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"title\":\"Thông báo\",\"content\":\"Nội dung\",\"targetType\":\"APARTMENT\",\"targetValue\":\"" + apartment.getId() + "\"}"))
                .andExpect(status().isOk());
    }

    private String body(String scope) {
        return switch (scope) {
            case "ALL" -> ALL_BODY;
            case "BLOCK" -> "{\"title\":\" Thông báo \",\"content\":\"Nội dung\",\"targetType\":\"BLOCK\",\"targetValue\":\"A\"}";
            case "FLOOR" -> "{\"title\":\"Thông báo\",\"content\":\"Nội dung\",\"targetType\":\"FLOOR\",\"targetValue\":\"1\"}";
            case "FLOOR_BLOCK" -> "{\"title\":\"Thông báo\",\"content\":\"Nội dung\",\"targetType\":\"FLOOR\",\"targetValue\":\"1\",\"targetBlock\":\"A\"}";
            case "APARTMENT" -> "{\"title\":\"Thông báo\",\"content\":\"Nội dung\",\"targetType\":\"APARTMENT\",\"targetValue\":\"" + units.get(1).getId() + "\"}";
            default -> throw new IllegalArgumentException(scope);
        };
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "send" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(ALL_BODY);
            case "list" -> get(BASE);
            case "targets" -> get(BASE + "/targets");
            case "inbox" -> get(BASE + "/me");
            case "detail" -> get(BASE + "/" + UUID.randomUUID());
            default -> throw new IllegalArgumentException(operation);
        };
    }

    @Test void adminCanChangeAudienceThenDeleteWithoutLeavingResidentAccess() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(ALL_BODY)).andExpect(status().isOk());
        UUID id = latest.getId();
        var sentTime = latest.getSendTime();
        mvc.perform(put(BASE + "/" + id).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":"Updated for B","content":"Updated content","targetType":"BLOCK","targetValue":"B","priority":"HIGH"}
                    """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("Updated for B"))
                .andExpect(jsonPath("$.data.targetValue").value("B"));
        assertEquals(sentTime, latest.getSendTime());
        mvc.perform(get(BASE + "/" + id).with(user("resident-a1").roles("RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/me").with(user("resident-b1").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].title").value("Updated for B"));
        mvc.perform(delete(BASE + "/" + id).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        assertFalse(sent.containsKey(id)); assertFalse(delivered.containsKey(id));
        mvc.perform(get(BASE + "/" + id).with(user("admin").roles("ADMIN"))).andExpect(status().isBadRequest());
    }

    @ParameterizedTest @ValueSource(strings = {"manager", "resident-a1", "tech", "accountant"})
    void nonAdminCannotEditOrDeleteEvenWithDirectRequests(String name) throws Exception {
        String role = accounts.get(name).getRole().name();
        String path = BASE + "/" + UUID.randomUUID();
        mvc.perform(put(path).with(user(name).roles(role)).contentType(MediaType.APPLICATION_JSON).content(ALL_BODY))
                .andExpect(status().isForbidden());
        mvc.perform(delete(path).with(user(name).roles(role))).andExpect(status().isForbidden());
        verifyNoInteractions(notifications, recipients);
    }

    @Test void invalidUpdateIsRejectedBeforeRepositoryAccess() throws Exception {
        mvc.perform(put(BASE + "/" + UUID.randomUUID()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":" ","content":"Content","targetType":"ALL"}
                    """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(notifications, recipients);
    }

    private void addAccount(String username, UserRole role) {
        User account = User.builder().username(username).role(role).password("not-for-api").build();
        account.setId(UUID.randomUUID());
        accounts.put(username, account);
        when(users.findByUsername(username)).thenReturn(Optional.of(account));
    }

    private Apartment apartment(String number, String block, int floor) {
        Apartment apartment = Apartment.builder().apartmentNumber(number).block(block).floor(floor).build();
        apartment.setId(UUID.randomUUID());
        return apartment;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean NotificationRepository notifications() { return mock(NotificationRepository.class); }
        @Bean NotificationRecipientRepository recipients() { return mock(NotificationRecipientRepository.class); }
        @Bean ApartmentRepository apartments() { return mock(ApartmentRepository.class); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean INotificationService service(NotificationRepository notifications, NotificationRecipientRepository recipients,
                ApartmentRepository apartments, UserRepository users) {
            return new NotificationService(notifications, recipients, apartments, users,
                    Mappers.getMapper(NotificationMapper.class), CLOCK);
        }
        @Bean NotificationController controller(INotificationService service) { return new NotificationController(service); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }
        @Bean AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
    }
}

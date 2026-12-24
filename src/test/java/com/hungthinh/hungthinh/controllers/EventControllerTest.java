package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.EventMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.entities.bases.Event;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.repositories.EventRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.implement.EventService;
import com.hungthinh.hungthinh.services.interfaces.IEventService;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {EventControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(username = "manager", roles = "MANAGER")
class EventControllerTest {
    private static final String BASE = "/api/events";
    private static final UUID ID = UUID.fromString("23122523-0000-4000-8000-000000000030");
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 24, 8, 0);
    private static final String CREATE_BODY = """
            {"title":" Họp cư dân ","startTime":"2026-12-24T08:00:00",
             "endTime":"2026-12-24T09:00:00","location":" Hội trường ","eventType":" Họp cư dân "}
            """;
    private static final String UPDATE_BODY = """
            {"title":"Lịch mới","startTime":"2026-12-25T08:00:00","isPublic":false}
            """;

    @Autowired private WebApplicationContext context;
    @Autowired private EventRepository events;
    @Autowired private UserRepository users;
    private MockMvc mvc;
    private Event event;
    private User manager;

    @BeforeEach
    void setUp() {
        reset(events, users);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        manager = account("manager", UserRole.MANAGER);
        account("admin", UserRole.ADMIN);
        account("resident", UserRole.RESIDENT);
        account("tech", UserRole.TECHNICIAN);
        account("accountant", UserRole.ACCOUNTANT);
        event = Event.builder().title("Lịch hiện có").startTime(START).endTime(START.plusHours(1))
                .location("Hội trường").eventType("Họp cư dân").createdBy(manager).isPublic(true).build();
        event.setId(ID);
        when(events.findWithDetailsById(ID)).thenAnswer(invocation -> Optional.ofNullable(event));
        when(events.findByIdForUpdate(ID)).thenAnswer(invocation -> Optional.ofNullable(event));
        when(events.saveAndFlush(any())).thenAnswer(invocation -> {
            event = invocation.getArgument(0);
            if (event.getId() == null) {
                event.setId(ID);
            }
            return event;
        });
        doAnswer(invocation -> { event = null; return null; }).when(events).delete(any(Event.class));
    }

    @Test
    void createBindsJsonNormalizesFieldsAndDefaultsPublic() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data").value(ID.toString()));
        assertEquals("Họp cư dân", event.getTitle());
        assertEquals("Hội trường", event.getLocation());
        assertEquals("Họp cư dân", event.getEventType());
        assertSame(manager, event.getCreatedBy());
        assertTrue(event.getIsPublic());
        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isPublic").value(true))
                .andExpect(jsonPath("$.data.startTime").value("2026-12-24T08:00:00"))
                .andExpect(jsonPath("$.data.createdByUsername").value("manager"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void anotherManagerCanPutWithoutReplacingOriginalCreatorAndCanClearOptionalValues() throws Exception {
        event.setDescription("old description");
        var created = event.getCreateTime();
        mvc.perform(put(BASE + "/" + ID).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        assertEquals("Lịch mới", event.getTitle());
        assertFalse(event.getIsPublic());
        assertEquals(START.plusDays(1), event.getStartTime());
        assertNull(event.getDescription());
        assertNull(event.getEndTime());
        assertNull(event.getEventType());
        assertNull(event.getLocation());
        assertSame(manager, event.getCreatedBy());
        assertEquals(created, event.getCreateTime());
    }

    @Test
    void deleteRemovesEventAndSubsequentLookupReturnsUserError() throws Exception {
        mvc.perform(delete(BASE + "/" + ID)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        assertNull(event);
        verify(events).flush();
        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.userMessage").value("Sự kiện không tồn tại"));
    }

    @ParameterizedTest
    @CsvSource({"resident,RESIDENT", "tech,TECHNICIAN", "accountant,ACCOUNTANT"})
    void nonManagementReadsPublicOnlyAndCannotRequestPrivateEvents(String username, String role) throws Exception {
        when(events.search(null, null, true, null)).thenReturn(List.of(event));
        mvc.perform(get(BASE).with(user(username).roles(role)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].isPublic").value(true));
        verify(events).search(null, null, true, null);
        mvc.perform(get(BASE + "/" + ID).with(user(username).roles(role))).andExpect(status().isOk());
        event.setIsPublic(false);
        mvc.perform(get(BASE + "/" + ID).with(user(username).roles(role)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get(BASE).with(user(username).roles(role)).param("isPublic", "false"))
                .andExpect(status().isForbidden());
        verify(events, never()).search(any(), any(), eq(false), any());
    }

    @ParameterizedTest
    @CsvSource({"manager,MANAGER", "admin,ADMIN"})
    void managementCanViewAndFilterPrivateEvents(String username, String role) throws Exception {
        event.setIsPublic(false);
        when(events.search(null, null, false, null)).thenReturn(List.of(event));
        mvc.perform(get(BASE + "/" + ID).with(user(username).roles(role)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.isPublic").value(false));
        mvc.perform(get(BASE).with(user(username).roles(role)).param("isPublic", "false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].isPublic").value(false));
    }

    @Test
    void listBindsTimeRangeVisibilityAndNormalizedType() throws Exception {
        when(events.search(START, START.plusHours(1), true, "Họp cư dân")).thenReturn(List.of(event));
        mvc.perform(get(BASE).param("fromTime", "2026-12-24T08:00:00").param("toTime", "2026-12-24T09:00:00")
                        .param("isPublic", "true").param("eventType", " Họp cư dân "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(ID.toString()));
        verify(events).search(START, START.plusHours(1), true, "Họp cư dân");
        mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(events).search(null, null, null, null);
    }

    @Test
    void invalidPutCannotAccidentallyPublishPrivateEvent() throws Exception {
        event.setIsPublic(false);
        mvc.perform(put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Lịch mới\",\"startTime\":\"2026-12-24T08:00:00\"}"))
                .andExpect(status().isBadRequest());
        assertFalse(event.getIsPublic());
        verify(events, never()).saveAndFlush(any());
    }

    @Test
    void pointEventsAndEqualFilterEndpointsAreAccepted() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Thông tin lịch\",\"startTime\":\"2026-12-24T08:00:00\",\"endTime\":\"2026-12-24T08:00:00\",\"isPublic\":false}"))
                .andExpect(status().isOk());
        assertEquals(event.getStartTime(), event.getEndTime());
        assertFalse(event.getIsPublic());
        mvc.perform(get(BASE).param("fromTime", "2026-12-24T08:00:00").param("toTime", "2026-12-24T08:00:00"))
                .andExpect(status().isOk());
        verify(events).search(START, START, null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "",
            "{\"title\":\" \",\"startTime\":\"2026-12-24T08:00:00\"}",
            "{\"title\":\"Lịch\"}",
            "{\"title\":\"Lịch\",\"startTime\":\"bad-time\"}",
            "{\"title\":\"Lịch\",\"startTime\":\"2026-12-24T08:00:00\",\"endTime\":\"2026-12-24T07:00:00\"}",
            "{\"title\":\"Lịch\",\"startTime\":\"2026-12-24T08:00:00\",\"isPublic\":\"INVALID\"}"})
    void invalidCreateBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(events, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"title\":\"Lịch\",\"isPublic\":false}",
            "{\"title\":\"Lịch\",\"startTime\":\"2026-12-24T08:00:00\",\"isPublic\":null}",
            "{\"title\":\"Lịch\",\"startTime\":\"2026-12-24T08:00:00\",\"endTime\":\"2026-12-24T07:00:00\",\"isPublic\":true}"})
    void invalidPutBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(events, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bad-id", "?fromTime=bad-time", "?toTime=2026-12-24", "?isPublic=INVALID",
            "?fromTime=2026-12-24T09:00:00&toTime=2026-12-24T08:00:00"})
    void invalidParametersReturnBadRequest(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
    }

    @ParameterizedTest
    @CsvSource({"manager,MANAGER,create", "manager,MANAGER,update", "manager,MANAGER,delete",
            "admin,ADMIN,create", "admin,ADMIN,update", "admin,ADMIN,delete"})
    void managementCanPerformCrud(String username, String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user(username).roles(role)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
    }

    @ParameterizedTest
    @CsvSource({"resident,RESIDENT,create", "resident,RESIDENT,update", "resident,RESIDENT,delete",
            "tech,TECHNICIAN,create", "tech,TECHNICIAN,update", "tech,TECHNICIAN,delete",
            "accountant,ACCOUNTANT,create", "accountant,ACCOUNTANT,update", "accountant,ACCOUNTANT,delete"})
    void nonManagementCannotWriteEvents(String username, String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user(username).roles(role))).andExpect(status().isForbidden());
        verify(events, never()).saveAndFlush(any());
        verify(events, never()).delete(any(Event.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "update", "delete", "list", "detail"})
    @WithAnonymousUser
    void publicStillRequiresAuthenticatedAccount(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        verify(events, never()).saveAndFlush(any());
        verify(events, never()).delete(any(Event.class));
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "create" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY);
            case "update" -> put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY);
            case "delete" -> delete(BASE + "/" + ID);
            case "list" -> get(BASE);
            case "detail" -> get(BASE + "/" + ID);
            default -> throw new IllegalArgumentException(operation);
        };
    }

    private User account(String username, UserRole role) {
        User account = User.builder().username(username).role(role).password("not-for-api").build();
        account.setId(UUID.randomUUID());
        when(users.findByUsername(username)).thenReturn(Optional.of(account));
        return account;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean EventRepository events() { return mock(EventRepository.class); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean IEventService service(EventRepository events, UserRepository users) {
            return new EventService(events, users, Mappers.getMapper(EventMapper.class));
        }
        @Bean EventController controller(IEventService service) { return new EventController(service); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }
        @Bean AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
    }
}

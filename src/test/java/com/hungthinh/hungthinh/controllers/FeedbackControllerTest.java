package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.FeedbackMapper;
import com.hungthinh.hungthinh.mapper.ResidentMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentAccountRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.FeedbackRepository;
import com.hungthinh.hungthinh.repositories.ResidentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.implement.FeedbackService;
import com.hungthinh.hungthinh.services.implement.ResidentService;
import com.hungthinh.hungthinh.services.interfaces.IFeedbackService;
import com.hungthinh.hungthinh.services.interfaces.IResidentService;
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
import org.springframework.security.access.AccessDeniedException;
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
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {FeedbackControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(username = "resident", roles = "RESIDENT")
class FeedbackControllerTest {
    private static final String BASE = "/api/feedbacks";
    private static final UUID ID = UUID.fromString("23122523-0000-4000-8000-000000000020");
    private static final UUID RESIDENT_RECORD_ID = UUID.fromString("23122523-0000-4000-8000-000000000021");
    private static final String CREATE_BODY = """
            {"apartmentNumber":" A101 ","title":" Rò nước ",
             "content":" Kiểm tra đường ống ","category":"MAINTENANCE"}
            """;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private FeedbackRepository feedbacks;
    @Autowired
    private ApartmentRepository apartments;
    @Autowired
    private ResidentRepository residents;
    @Autowired
    private UserRepository users;
    @Autowired
    private IResidentService residentService;

    private MockMvc mvc;
    private User resident;
    private User tenant;
    private User manager;
    private User technician;
    private User accountant;
    private Apartment apartment;
    private Resident residentRecord;
    private Feedback feedback;

    @BeforeEach
    void setUp() {
        reset(feedbacks, apartments, residents, users);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        resident = account("resident", UserRole.RESIDENT);
        tenant = account("tenant", UserRole.RESIDENT);
        manager = account("manager", UserRole.MANAGER);
        technician = account("tech", UserRole.TECHNICIAN);
        accountant = account("accountant", UserRole.ACCOUNTANT);
        User admin = account("admin", UserRole.ADMIN);
        for (User actor : List.of(resident, tenant, manager, technician, accountant, admin)) {
            when(users.findByUsername(actor.getUsername())).thenReturn(Optional.of(actor));
            when(users.findById(actor.getId())).thenReturn(Optional.of(actor));
        }
        apartment = Apartment.builder().apartmentNumber("A101").owner(resident).block("A").build();
        apartment.setId(UUID.randomUUID());
        when(apartments.findByApartmentNumber("A101")).thenReturn(Optional.of(apartment));
        residentRecord = Resident.builder().fullName("Người thuê").apartment(apartment).build();
        residentRecord.setId(RESIDENT_RECORD_ID);
        when(residents.findById(RESIDENT_RECORD_ID)).thenReturn(Optional.of(residentRecord));
        when(residents.existsByUserIdAndApartmentId(any(UUID.class), eq(apartment.getId())))
                .thenAnswer(invocation -> residentRecord.getUser() != null
                        && Objects.equals(residentRecord.getUser().getId(), invocation.getArgument(0)));
        feedback = new Feedback();
        feedback.setId(ID);
        feedback.setTitle("Rò nước");
        feedback.setContent("Kiểm tra đường ống");
        feedback.setCategory("MAINTENANCE");
        feedback.setResident(resident);
        feedback.setApartment(apartment);
        when(feedbacks.findWithDetailsById(ID)).thenAnswer(invocation -> Optional.of(feedback));
        when(feedbacks.findByIdForUpdate(ID)).thenAnswer(invocation -> Optional.of(feedback));
        when(feedbacks.saveAndFlush(any())).thenAnswer(invocation -> {
            feedback = invocation.getArgument(0);
            if (feedback.getId() == null) {
                feedback.setId(ID);
            }
            return feedback;
        });
    }

    @Test
    void fullWorkflowResidentSubmitsManagerAssignsStaffResolvesAndResidentCloses() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(ID.toString()));
        assertSame(resident, feedback.getResident());
        assertEquals(FeedbackStatus.PENDING, feedback.getStatus());
        assertEquals("Rò nước", feedback.getTitle());
        mvc.perform(patch(BASE + "/" + ID + "/assignment").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assignedToId\":\"" + technician.getId() + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("tech").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("tech").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\",\"response\":\"Đã sửa xong\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/" + ID).with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categoryDisplay").value("Bảo trì"))
                .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                .andExpect(jsonPath("$.data.response").value("Đã sửa xong"))
                .andExpect(jsonPath("$.data.residentUsername").value("resident"))
                .andExpect(jsonPath("$.data.assignedToUsername").value("tech"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("resident").roles("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());
        assertEquals(FeedbackStatus.CLOSED, feedback.getStatus());
    }

    @Test
    void linkedTenantCanSubmitAndUnlinkRevokesNewSubmissionsButNotHistory() throws Exception {
        mvc.perform(post(BASE).with(user("tenant").roles("RESIDENT")).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/residents/" + RESIDENT_RECORD_ID + "/account").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + tenant.getId() + "\"}"))
                .andExpect(status().isOk());
        assertSame(tenant, residentRecord.getUser());
        mvc.perform(post(BASE).with(user("tenant").roles("RESIDENT")).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isOk());
        assertSame(tenant, feedback.getResident());
        mvc.perform(put("/api/residents/" + RESIDENT_RECORD_ID + "/account").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":null}"))
                .andExpect(status().isOk());
        assertNull(residentRecord.getUser());
        mvc.perform(post(BASE).with(user("tenant").roles("RESIDENT")).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/" + ID).with(user("tenant").roles("RESIDENT"))).andExpect(status().isOk());
    }

    @Test
    void anotherResidentAndUnassignedStaffCannotReadOrMutateFeedback() throws Exception {
        mvc.perform(get(BASE + "/" + ID).with(user("tenant").roles("RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/" + ID).with(user("tech").roles("TECHNICIAN"))).andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + ID + "/response").with(user("tech").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"response\":\"Trả lời\"}"))
                .andExpect(status().isForbidden());
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void reassignmentRevokesPreviousHandlerAccess() throws Exception {
        feedback.setAssignedTo(technician);
        mvc.perform(get(BASE + "/" + ID).with(user("tech").roles("TECHNICIAN"))).andExpect(status().isOk());
        mvc.perform(patch(BASE + "/" + ID + "/assignment").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assignedToId\":\"" + accountant.getId() + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/" + ID).with(user("tech").roles("TECHNICIAN"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/" + ID).with(user("accountant").roles("ACCOUNTANT"))).andExpect(status().isOk());
    }

    @Test
    void residentFiltersAreScopedToOwnAuthorAndDatesIncludeEndDay() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 23);
        when(feedbacks.search("A101", "MAINTENANCE", FeedbackStatus.PENDING, resident.getId(), null,
                date.atStartOfDay(), date.plusDays(1).atStartOfDay())).thenReturn(List.of(feedback));
        mvc.perform(get(BASE).param("apartmentNumber", " A101 ").param("category", "MAINTENANCE")
                        .param("status", "PENDING").param("fromDate", "2026-12-23").param("toDate", "2026-12-23"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].title").value("Rò nước"));
        mvc.perform(get(BASE).param("residentId", tenant.getId().toString())).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"tech,TECHNICIAN", "accountant,ACCOUNTANT"})
    void staffListsAreAlwaysScopedToAssignment(String username, String role) throws Exception {
        User staff = username.equals("tech") ? technician : accountant;
        mvc.perform(get(BASE).with(user(username).roles(role))).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(feedbacks).search(null, null, null, null, staff.getId(), null, null);
        mvc.perform(get(BASE).with(user(username).roles(role)).param("assignedToId", manager.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"admin,ADMIN", "manager,MANAGER"})
    void managementCanReadUnassignedFeedbackAndListWithoutForcedScope(String username, String role) throws Exception {
        mvc.perform(get(BASE + "/" + ID).with(user(username).roles(role))).andExpect(status().isOk());
        mvc.perform(get(BASE).with(user(username).roles(role))).andExpect(status().isOk());
        verify(feedbacks).search(null, null, null, null, null, null, null);
    }

    @Test
    void categoryAndAssigneeDropdownsReturnSafeMetadata() throws Exception {
        mvc.perform(get(BASE + "/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data[0].code").value("MAINTENANCE"));
        when(users.findByRoleInOrderByUsernameAsc(anyCollection())).thenReturn(List.of(technician, accountant));
        mvc.perform(get(BASE + "/assignees").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].username").value("tech"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist());
    }

    @Test
    void residentCannotForgeStaffResponseOrCloseAnotherAuthorsFeedback() throws Exception {
        feedback.setStatus(FeedbackStatus.RESOLVED);
        feedback.setResponse("BQL đã trả lời");
        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\",\"response\":\"Sửa câu trả lời\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("tenant").roles("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isForbidden());
        assertEquals("BQL đã trả lời", feedback.getResponse());
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void startRequiresAssignmentResolveRequiresReplyAndManagerCanRejectWithReason() throws Exception {
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isBadRequest());
        feedback.setAssignedTo(technician);
        feedback.setStatus(FeedbackStatus.IN_PROGRESS);
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("tech").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isBadRequest());
        feedback.setStatus(FeedbackStatus.PENDING);
        mvc.perform(patch(BASE + "/" + ID + "/status").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\",\"response\":\"Trùng phản ánh\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void closedFeedbackRejectsFurtherResponsesAndBlankOrLongRepliesAreInvalid() throws Exception {
        feedback.setAssignedTo(technician);
        for (String body : List.of("{\"response\":\" \"}", "{\"response\":\"" + "a".repeat(5001) + "\"}")) {
            mvc.perform(patch(BASE + "/" + ID + "/response").with(user("tech").roles("TECHNICIAN"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        feedback.setStatus(FeedbackStatus.CLOSED);
        mvc.perform(patch(BASE + "/" + ID + "/response").with(user("tech").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"response\":\"Sửa\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void accountLinkRejectsStaffAccountsAndMissingRecordsAndServiceChecksManagerRole() throws Exception {
        mvc.perform(put("/api/residents/" + RESIDENT_RECORD_ID + "/account").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + technician.getId() + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/residents/" + UUID.randomUUID() + "/account").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":null}"))
                .andExpect(status().isBadRequest());
        assertThrows(AccessDeniedException.class, () -> residentService.linkResidentAccount(
                RESIDENT_RECORD_ID, ResidentAccountRequest.builder().userId(resident.getId()).build()));
        verify(residents, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "",
            "{\"apartmentNumber\":\"A101\",\"title\":\" \",\"content\":\"Nội dung\",\"category\":\"OTHER\"}",
            "{\"apartmentNumber\":\"A101\",\"title\":\"Tiêu đề\",\"content\":\" \",\"category\":\"OTHER\"}",
            "{\"apartmentNumber\":\"A101\",\"title\":\"Tiêu đề\",\"content\":\"Nội dung\"}",
            "{\"apartmentNumber\":\"A101\",\"title\":\"Tiêu đề\",\"content\":\"Nội dung\",\"category\":\"INVALID\"}"})
    void invalidCreateBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bad-id", "?category=INVALID", "?status=INVALID", "?residentId=bad-id",
            "?fromDate=bad-date", "?fromDate=2026-12-24&toDate=2026-12-23"})
    void invalidQueryParametersReturnBadRequest(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
    }

    @ParameterizedTest
    @CsvSource({"admin,ADMIN,create", "manager,MANAGER,create", "tech,TECHNICIAN,create", "accountant,ACCOUNTANT,create",
            "resident,RESIDENT,assignment", "tech,TECHNICIAN,assignment", "accountant,ACCOUNTANT,assignment",
            "resident,RESIDENT,response", "resident,RESIDENT,assignees", "tech,TECHNICIAN,assignees",
            "resident,RESIDENT,link", "tech,TECHNICIAN,link", "accountant,ACCOUNTANT,link"})
    void endpointRoleRestrictionsAreEnforced(String username, String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user(username).roles(role))).andExpect(status().isForbidden());
        verify(feedbacks, never()).saveAndFlush(any());
        verify(residents, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "detail", "list", "assignment", "response", "status", "categories", "assignees", "link"})
    @WithAnonymousUser
    void anonymousRequestsAreRejected(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        verify(feedbacks, never()).saveAndFlush(any());
        verify(residents, never()).saveAndFlush(any());
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "create" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY);
            case "detail" -> get(BASE + "/" + ID);
            case "list" -> get(BASE);
            case "assignment" -> patch(BASE + "/" + ID + "/assignment").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"assignedToId\":\"" + technician.getId() + "\"}");
            case "response" -> patch(BASE + "/" + ID + "/response").contentType(MediaType.APPLICATION_JSON).content("{\"response\":\"Trả lời\"}");
            case "status" -> patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}");
            case "categories" -> get(BASE + "/categories");
            case "assignees" -> get(BASE + "/assignees");
            case "link" -> put("/api/residents/" + RESIDENT_RECORD_ID + "/account").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userId\":\"" + tenant.getId() + "\"}");
            default -> throw new IllegalArgumentException(operation);
        };
    }

    private User account(String username, UserRole role) {
        User user = User.builder().username(username).role(role).password("not-for-api").build();
        user.setId(UUID.randomUUID());
        return user;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean FeedbackRepository feedbacks() { return mock(FeedbackRepository.class); }
        @Bean ApartmentRepository apartments() { return mock(ApartmentRepository.class); }
        @Bean ResidentRepository residents() { return mock(ResidentRepository.class); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean
        IFeedbackService feedbackService(FeedbackRepository feedbacks, ApartmentRepository apartments,
                ResidentRepository residents, UserRepository users) {
            return new FeedbackService(feedbacks, apartments, residents, users, Mappers.getMapper(FeedbackMapper.class));
        }
        @Bean
        IResidentService residentService(ResidentRepository residents, ApartmentRepository apartments, UserRepository users) {
            return new ResidentService(residents, Mappers.getMapper(ResidentMapper.class), apartments, users,
                    new com.hungthinh.hungthinh.models.security.AccessPolicy(users, residents));
        }
        @Bean FeedbackController controller(IFeedbackService service) { return new FeedbackController(service); }
        @Bean ResidentAccountController accounts(IResidentService service) { return new ResidentAccountController(service); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }
        @Bean AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
    }
}

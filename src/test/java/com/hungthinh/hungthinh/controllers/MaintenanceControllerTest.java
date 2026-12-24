package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.MaintenanceMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.repositories.DeviceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.implement.MaintenanceService;
import com.hungthinh.hungthinh.services.interfaces.IMaintenanceService;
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
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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

@SpringJUnitWebConfig(classes = {MaintenanceControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(username = "manager", roles = "MANAGER")
class MaintenanceControllerTest {
    private static final String BASE = "/api/maintenances";
    private static final UUID JOB_ID = UUID.fromString("23122523-0000-4000-8000-000000000010");
    private static final UUID DEVICE_ID = UUID.fromString("23122523-0000-4000-8000-000000000011");
    private static final UUID TECH_ID = UUID.fromString("23122523-0000-4000-8000-000000000012");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String CREATE_BODY = """
            {"deviceId":"23122523-0000-4000-8000-000000000011",
             "description":" Bảo trì định kỳ ","scheduledDate":"2026-12-23",
             "technicianId":"23122523-0000-4000-8000-000000000012"}
            """;
    private static final String UPDATE_BODY = """
            {"description":"Lịch mới","scheduledDate":"2026-12-24"}
            """;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private MaintenanceRepository maintenances;
    @Autowired
    private DeviceRepository devices;
    @Autowired
    private UserRepository users;
    private MockMvc mvc;
    private Device device;
    private Maintenance job;
    private User technician;

    @BeforeEach
    void setUp() {
        reset(maintenances, devices, users);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        User manager = userEntity(UUID.randomUUID(), "manager", UserRole.MANAGER);
        technician = userEntity(TECH_ID, "tech", UserRole.TECHNICIAN);
        when(users.findByUsername("manager")).thenReturn(Optional.of(manager));
        when(users.findByUsername("tech")).thenReturn(Optional.of(technician));
        when(users.findById(TECH_ID)).thenReturn(Optional.of(technician));
        device = new Device();
        device.setId(DEVICE_ID);
        device.setDeviceCode("TM-01");
        device.setDeviceName("Thang máy 1");
        device.setInstallationDate(TODAY.minusYears(1));
        when(devices.findByIdForUpdate(DEVICE_ID)).thenReturn(Optional.of(device));
        job = new Maintenance();
        job.setId(JOB_ID);
        job.setDevice(device);
        job.setTechnician(technician);
        job.setDescription("Bảo trì định kỳ");
        job.setScheduledDate(TODAY);
        when(maintenances.findDeviceIdById(JOB_ID)).thenReturn(Optional.of(DEVICE_ID));
        when(maintenances.findByIdForUpdate(JOB_ID)).thenReturn(Optional.of(job));
        when(maintenances.findWithDetailsById(JOB_ID)).thenReturn(Optional.of(job));
    }

    @Test
    void createBindsRequestAndSavesScheduledMaintenance() throws Exception {
        when(maintenances.saveAndFlush(any())).thenAnswer(invocation -> {
            Maintenance saved = invocation.getArgument(0);
            saved.setId(JOB_ID);
            return saved;
        });
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data").value(JOB_ID.toString()));
        verify(maintenances).saveAndFlush(argThat(saved -> saved.getStatus() == MaintenanceStatus.SCHEDULED
                && "Bảo trì định kỳ".equals(saved.getDescription()) && saved.getTechnician() == technician));
    }

    @Test
    void putReplacesScheduleAndCanClearAssignment() throws Exception {
        mvc.perform(put(BASE + "/" + JOB_ID).contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        assertEquals("Lịch mới", job.getDescription());
        assertEquals(TODAY.plusDays(1), job.getScheduledDate());
        assertNull(job.getTechnician());
    }

    @Test
    void assignmentRequiresTechnicianRole() throws Exception {
        mvc.perform(patch(BASE + "/" + JOB_ID + "/assignment").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + TECH_ID + "\"}"))
                .andExpect(status().isOk());
        technician.setRole(UserRole.RESIDENT);
        mvc.perform(patch(BASE + "/" + JOB_ID + "/assignment").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + TECH_ID + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "tech", roles = "TECHNICIAN")
    void assignedTechnicianStartsAndCompletesJobWithActualCost() throws Exception {
        mvc.perform(patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        assertEquals(DeviceStatus.UNDER_MAINTENANCE, device.getStatus());
        mvc.perform(patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\",\"cost\":200000,\"notes\":\"Đã kiểm tra\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        assertEquals(MaintenanceStatus.COMPLETED, job.getStatus());
        assertEquals(new BigDecimal("200000.00"), job.getCost());
        assertEquals(TODAY, job.getCompletedDate());
        assertEquals(TODAY, device.getLastMaintenanceDate());
        assertEquals(DeviceStatus.ACTIVE, device.getStatus());
        mvc.perform(get(BASE + "/" + JOB_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.cost").value(200000))
                .andExpect(jsonPath("$.data.completedDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.technicianUsername").value("tech"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @WithMockUser(username = "tech", roles = "TECHNICIAN")
    void technicianCannotReadOrChangeAnothersJobAndCannotCancelOwn() throws Exception {
        job.setTechnician(userEntity(UUID.randomUUID(), "other", UserRole.TECHNICIAN));
        mvc.perform(get(BASE + "/" + JOB_ID)).andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(false));
        job.setTechnician(technician);
        mvc.perform(patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isForbidden());
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    @WithMockUser(username = "tech", roles = "TECHNICIAN")
    void technicianListIsScopedToSelf() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(maintenances).search(null, TECH_ID, null, null, null);
        mvc.perform(get(BASE).param("technicianId", UUID.randomUUID().toString())).andExpect(status().isForbidden());
    }

    @Test
    void managerListSupportsAllFiltersAndMapsResponse() throws Exception {
        when(maintenances.search(DEVICE_ID, TECH_ID, MaintenanceStatus.SCHEDULED, TODAY, TODAY.plusDays(1)))
                .thenReturn(List.of(job));
        mvc.perform(get(BASE).param("deviceId", DEVICE_ID.toString()).param("technicianId", TECH_ID.toString())
                        .param("status", "SCHEDULED").param("fromDate", TODAY.toString())
                        .param("toDate", TODAY.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].deviceCode").value("TM-01"))
                .andExpect(jsonPath("$.data[0].technicianUsername").value("tech"))
                .andExpect(jsonPath("$.data[0].statusDisplay").value("Đã lên lịch"));
    }

    @Test
    void techniciansRouteReturnsOnlyIdAndUsername() throws Exception {
        when(users.findByRoleOrderByUsernameAsc(UserRole.TECHNICIAN)).thenReturn(List.of(technician));
        mvc.perform(get(BASE + "/technicians"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(TECH_ID.toString()))
                .andExpect(jsonPath("$.data[0].username").value("tech"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist());
    }

    @Test
    void completedCostCanBeCorrectedWithoutChangingCompletionDate() throws Exception {
        job.setStatus(MaintenanceStatus.COMPLETED);
        job.setCompletedDate(TODAY.minusDays(1));
        mvc.perform(patch(BASE + "/" + JOB_ID + "/cost").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cost\":0}"))
                .andExpect(status().isOk());
        assertEquals(new BigDecimal("0.00"), job.getCost());
        assertEquals(TODAY.minusDays(1), job.getCompletedDate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "",
            "{\"deviceId\":\"not-a-uuid\",\"description\":\"Nội dung\",\"scheduledDate\":\"2026-12-23\"}",
            "{\"deviceId\":\"23122523-0000-4000-8000-000000000011\",\"description\":\" \",\"scheduledDate\":\"2026-12-23\"}",
            "{\"deviceId\":\"23122523-0000-4000-8000-000000000011\",\"description\":\"Nội dung\",\"scheduledDate\":\"2026-12-22\"}"})
    void invalidCreateBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":\"INVALID\"}", "{\"status\":\"COMPLETED\"}",
            "{\"status\":\"COMPLETED\",\"cost\":-1}", "{\"status\":\"COMPLETED\",\"cost\":1.001}",
            "{\"status\":\"COMPLETED\",\"cost\":10000000000000}",
            "{\"status\":\"COMPLETED\",\"cost\":0,\"completedDate\":\"2026-12-24\"}"})
    void invalidProgressReturnsBadRequest(String body) throws Exception {
        job.setStatus(MaintenanceStatus.IN_PROGRESS);
        mvc.perform(patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bad-id", "?status=INVALID", "?deviceId=invalid", "?fromDate=bad-date",
            "?fromDate=2026-12-24&toDate=2026-12-23"})
    void invalidParametersReturnBadRequest(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
    }

    @ParameterizedTest
    @CsvSource({"TECHNICIAN,create", "TECHNICIAN,update", "TECHNICIAN,assign", "TECHNICIAN,cost", "TECHNICIAN,technicians",
            "RESIDENT,list", "RESIDENT,detail", "RESIDENT,progress", "ACCOUNTANT,list", "ACCOUNTANT,create", "ACCOUNTANT,cost"})
    void roleRestrictionsAreEnforced(String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user("tech").roles(role))).andExpect(status().isForbidden());
        verify(maintenances, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "detail", "create", "update", "assign", "progress", "cost", "technicians"})
    @WithAnonymousUser
    void anonymousRequestsAreRejected(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        verify(maintenances, never()).saveAndFlush(any());
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "list" -> get(BASE);
            case "detail" -> get(BASE + "/" + JOB_ID);
            case "create" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY);
            case "update" -> put(BASE + "/" + JOB_ID).contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY);
            case "assign" -> patch(BASE + "/" + JOB_ID + "/assignment").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"technicianId\":\"" + TECH_ID + "\"}");
            case "progress" -> patch(BASE + "/" + JOB_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"IN_PROGRESS\"}");
            case "cost" -> patch(BASE + "/" + JOB_ID + "/cost").contentType(MediaType.APPLICATION_JSON).content("{\"cost\":0}");
            case "technicians" -> get(BASE + "/technicians");
            default -> throw new IllegalArgumentException(operation);
        };
    }

    private User userEntity(UUID id, String username, UserRole role) {
        User user = User.builder().username(username).role(role).password("never-expose-this").build();
        user.setId(id);
        return user;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig implements WebMvcConfigurer {
        @Bean
        MaintenanceRepository maintenances() { return mock(MaintenanceRepository.class); }
        @Bean
        DeviceRepository devices() { return mock(DeviceRepository.class); }
        @Bean
        UserRepository users() { return mock(UserRepository.class); }
        @Bean
        IMaintenanceService service(MaintenanceRepository maintenances, DeviceRepository devices, UserRepository users) {
            return new MaintenanceService(maintenances, devices, users, Mappers.getMapper(MaintenanceMapper.class), CLOCK);
        }
        @Bean
        MaintenanceController controller(IMaintenanceService service) { return new MaintenanceController(service); }
        @Bean
        GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }
        @Bean
        AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
        @Bean
        LocalValidatorFactoryBean validation() {
            LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
            validator.setConfigurationInitializer(configuration -> configuration.clockProvider(() -> CLOCK));
            return validator;
        }
        @Override
        public Validator getValidator() { return validation(); }
    }
}

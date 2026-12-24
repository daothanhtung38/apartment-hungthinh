package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.DeviceMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.repositories.DeviceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.services.implement.DeviceService;
import com.hungthinh.hungthinh.services.interfaces.IDeviceService;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises the actual controller, service, generated mapper and security configuration. */
@SpringJUnitWebConfig(classes = {DeviceControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(roles = "ADMIN")
class DeviceControllerTest {

    private static final String BASE = "/api/devices";
    private static final UUID ID = UUID.fromString("23122523-0000-4000-8000-000000000001");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final String CREATE_BODY = """
            {"deviceCode":" tm-01 ","deviceName":" Thang máy 1 ",
             "location":" Block A ","deviceType":" Thang máy "}
            """;
    private static final String UPDATE_BODY = """
            {"deviceName":"Tên mới","status":"BROKEN"}
            """;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private DeviceRepository deviceRepository;
    @Autowired
    private MaintenanceRepository maintenanceRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(deviceRepository, maintenanceRepository);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void createReadsJsonNormalizesFieldsAndDefaultsStatus() throws Exception {
        when(deviceRepository.saveAndFlush(any(Device.class))).thenAnswer(invocation -> {
            Device device = invocation.getArgument(0);
            device.setId(ID);
            return device;
        });

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data").value(ID.toString()));

        verify(deviceRepository).saveAndFlush(argThat(device ->
                "TM-01".equals(device.getDeviceCode()) && "Thang máy 1".equals(device.getDeviceName())
                        && "Block A".equals(device.getLocation()) && "Thang máy".equals(device.getDeviceType())
                        && device.getStatus() == DeviceStatus.ACTIVE));
    }

    @Test
    void getDetailIncludesDerivedDatesAndStates() throws Exception {
        Device device = stubDevice();
        device.setWarrantyExpiry(TODAY.plusDays(13));
        device.setLastMaintenanceDate(TODAY.minusDays(30));
        device.setMaintenanceCycleDays(30);

        mvc.perform(get(BASE + "/" + ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(ID.toString()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.statusDisplay").value("Hoạt động"))
                .andExpect(jsonPath("$.data.warrantyState").value("EXPIRING_SOON"))
                .andExpect(jsonPath("$.data.daysUntilWarrantyExpiry").value(13))
                .andExpect(jsonPath("$.data.nextMaintenanceDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.maintenanceState").value("DUE_TODAY"));
    }

    @Test
    void listCombinesAllFiltersAndSerializesResponse() throws Exception {
        when(deviceRepository.search("Camera", "Sảnh", DeviceStatus.BROKEN)).thenReturn(List.of(device()));

        mvc.perform(get(BASE).param("deviceType", " Camera ").param("location", " Sảnh ")
                        .param("status", "BROKEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data[0].deviceCode").value("TM-01"));

        verify(deviceRepository).search("Camera", "Sảnh", DeviceStatus.BROKEN);
    }

    @Test
    void optionalFiltersProduceEmptyListInsteadOfNull() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(deviceRepository).search(null, null, null);
    }

    @Test
    void putClearsOptionalFieldsAndPreservesDeviceCode() throws Exception {
        Device device = stubDevice();
        device.setLocation("Block A");
        device.setWarrantyExpiry(TODAY.plusDays(10));

        mvc.perform(put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));

        assertEquals("TM-01", device.getDeviceCode());
        verify(deviceRepository).saveAndFlush(argThat(saved ->
                saved.getLocation() == null && saved.getWarrantyExpiry() == null
                        && saved.getStatus() == DeviceStatus.BROKEN && "Tên mới".equals(saved.getDeviceName())));
    }

    @Test
    void deleteWithoutHistorySucceeds() throws Exception {
        Device device = stubDevice();
        mvc.perform(delete(BASE + "/" + ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true));
        verify(deviceRepository).delete(device);
        verify(deviceRepository).flush();
    }

    @Test
    void deleteWithHistoryReturnsUserErrorAndKeepsDevice() throws Exception {
        stubDevice();
        when(maintenanceRepository.existsByDeviceId(ID)).thenReturn(true);
        mvc.perform(delete(BASE + "/" + ID)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
        verify(deviceRepository, never()).delete(any());
    }

    @Test
    void alertsRouteUsesDefaultsAndIsNotTreatedAsUuid() throws Exception {
        mvc.perform(get(BASE + "/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.asOfDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.warrantyDays").value(30))
                .andExpect(jsonPath("$.data.maintenanceDays").value(7))
                .andExpect(jsonPath("$.data.warrantyAlerts").isEmpty())
                .andExpect(jsonPath("$.data.maintenanceAlerts").isEmpty());
        verify(deviceRepository, never()).findById(any());
    }

    @Test
    void alertsAcceptCustomWindows() throws Exception {
        mvc.perform(get(BASE + "/alerts").param("warrantyDays", "0").param("maintenanceDays", "365"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.warrantyDays").value(0))
                .andExpect(jsonPath("$.data.maintenanceDays").value(365));
        verify(deviceRepository).findByWarrantyExpiryLessThanEqualAndStatusNot(TODAY, DeviceStatus.INACTIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"deviceCode\":\"TM-01\"}",
            "{\"deviceCode\":\" \",\"deviceName\":\"Tên\"}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\" \"}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\"Tên\",\"maintenanceCycleDays\":0}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\"Tên\",\"maintenanceCycleDays\":-1}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\"Tên\",\"installationDate\":\"2099-01-01\"}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\"Tên\",\"status\":\"INVALID\"}",
            "{\"deviceCode\":\"TM-01\",\"deviceName\":\"Tên\",\"installationDate\":\"bad-date\"}",
            "{", "null", ""
    })
    void invalidCreateBodyReturnsBadRequestBeforeRepositoryAccess(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"deviceName\":\"Tên\"}", "{\"status\":\"ACTIVE\"}",
            "{\"deviceName\":\" \",\"status\":\"ACTIVE\"}"})
    void invalidPutBodyReturnsBadRequest(String body) throws Exception {
        mvc.perform(put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/not-a-uuid", "?status=INVALID", "/alerts?warrantyDays=abc",
            "/alerts?warrantyDays=-1", "/alerts?maintenanceDays=366"})
    void invalidParametersReturnBadRequestWithoutQuerying(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    @Test
    void missingDeviceReturnsUserError() throws Exception {
        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.userMessage").value("Thiết bị không tồn tại"));
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, list", "ADMIN, detail", "ADMIN, alerts",
            "MANAGER, list", "MANAGER, detail", "MANAGER, alerts",
            "TECHNICIAN, list", "TECHNICIAN, detail", "TECHNICIAN, alerts"})
    void permittedRolesCanReadDevices(String role, String operation) throws Exception {
        if (operation.equals("detail")) {
            stubDevice();
        }
        mvc.perform(request(operation).with(user("reader").roles(role))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, create", "ADMIN, update", "ADMIN, delete",
            "MANAGER, create", "MANAGER, update", "MANAGER, delete"})
    void adminAndManagerCanWriteDevices(String role, String operation) throws Exception {
        if (!operation.equals("create")) {
            stubDevice();
        }
        mvc.perform(request(operation).with(user("writer").roles(role)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "update", "delete"})
    @WithMockUser(roles = "TECHNICIAN")
    void technicianCannotWriteDevices(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().isForbidden());
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @CsvSource({"RESIDENT, list", "RESIDENT, detail", "RESIDENT, alerts", "RESIDENT, create",
            "RESIDENT, update", "RESIDENT, delete", "ACCOUNTANT, list", "ACCOUNTANT, detail",
            "ACCOUNTANT, alerts", "ACCOUNTANT, create", "ACCOUNTANT, update", "ACCOUNTANT, delete"})
    void otherRolesCannotAccessDevices(String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user("other").roles(role))).andExpect(status().isForbidden());
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "detail", "alerts", "create", "update", "delete"})
    @WithAnonymousUser
    void anonymousRequestsAreRejected(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "list" -> get(BASE);
            case "detail" -> get(BASE + "/" + ID);
            case "alerts" -> get(BASE + "/alerts");
            case "create" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY);
            case "update" -> put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY);
            case "delete" -> delete(BASE + "/" + ID);
            default -> throw new IllegalArgumentException("Unknown operation: " + operation);
        };
    }

    private Device stubDevice() {
        Device device = device();
        when(deviceRepository.findById(ID)).thenReturn(Optional.of(device));
        return device;
    }

    private Device device() {
        Device device = new Device();
        device.setId(ID);
        device.setDeviceCode("TM-01");
        device.setDeviceName("Thang máy 1");
        return device;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean
        DeviceRepository deviceRepository() {
            return mock(DeviceRepository.class);
        }

        @Bean
        MaintenanceRepository maintenanceRepository() {
            return mock(MaintenanceRepository.class);
        }

        @Bean
        IDeviceService deviceService(DeviceRepository devices, MaintenanceRepository maintenances) {
            Clock clock = Clock.fixed(Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
            return new DeviceService(devices, maintenances, Mappers.getMapper(DeviceMapper.class), clock);
        }

        @Bean
        DeviceController deviceController(IDeviceService service) {
            return new DeviceController(service);
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler();
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }

        @Bean
        AuthenticationProvider authenticationProvider() {
            return mock(AuthenticationProvider.class);
        }
    }
}

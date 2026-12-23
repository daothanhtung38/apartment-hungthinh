package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.OutstandingReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.YearlyFinancialReportResponse;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.services.interfaces.IFinancialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {FinancialControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(roles = "ACCOUNTANT")
class FinancialControllerTest {

    private static final String BASE = "/api/admin-accountant/financial";
    private static final String MONTHLY_REQUEST = """
            {"month": 3, "year": 2026, "block": "A"}
            """;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private IFinancialService financialService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(financialService);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void monthlyReportBindsBodyAndReturnsApiResult() throws Exception {
        FinancialReportResponse report = FinancialReportResponse.builder()
                .month(3).year(2026).block("A")
                .totalRevenue(new BigDecimal("2500000"))
                .totalOutstanding(new BigDecimal("1900000"))
                .apartmentDetails(List.of()).build();
        when(financialService.generateFinancialReport(any()))
                .thenReturn(ApiResult.success(report, "Thành công"));

        mvc.perform(post(BASE + "/monthly").contentType(MediaType.APPLICATION_JSON).content(MONTHLY_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.month").value(3))
                .andExpect(jsonPath("$.data.year").value(2026))
                .andExpect(jsonPath("$.data.block").value("A"))
                .andExpect(jsonPath("$.data.totalRevenue").value(2500000))
                .andExpect(jsonPath("$.data.totalOutstanding").value(1900000));

        verify(financialService).generateFinancialReport(argThat(request ->
                request.getMonth() == 3 && request.getYear() == 2026 && "A".equals(request.getBlock())));
    }

    @Test
    void outstandingReportPassesBlockFilter() throws Exception {
        when(financialService.getOutstandingReport("A"))
                .thenReturn(ApiResult.success(OutstandingReportResponse.builder()
                        .totalOutstanding(new BigDecimal("900"))
                        .totalOverdueInvoices(1).outstandingDetails(List.of()).build(), "Thành công"));

        mvc.perform(get(BASE + "/outstanding").param("block", "A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.totalOutstanding").value(900))
                .andExpect(jsonPath("$.data.totalOverdueInvoices").value(1));

        verify(financialService).getOutstandingReport("A");
    }

    @Test
    void yearlyReportPassesYearAndBlockFilter() throws Exception {
        when(financialService.getYearlyFinancialReport(2026, "A"))
                .thenReturn(ApiResult.success(YearlyFinancialReportResponse.builder()
                        .year(2026).block("A").totalYearRevenue(new BigDecimal("2500"))
                        .monthlyDetails(List.of()).build(), "Thành công"));

        mvc.perform(get(BASE + "/yearly").param("year", "2026").param("block", "A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.year").value(2026))
                .andExpect(jsonPath("$.data.block").value("A"))
                .andExpect(jsonPath("$.data.totalYearRevenue").value(2500));

        verify(financialService).getYearlyFinancialReport(2026, "A");
    }

    @Test
    void blockFilterIsOptionalForAllReports() throws Exception {
        when(financialService.generateFinancialReport(any()))
                .thenReturn(ApiResult.success(FinancialReportResponse.builder().build(), "Thành công"));
        when(financialService.getOutstandingReport(null))
                .thenReturn(ApiResult.success(OutstandingReportResponse.builder().build(), "Thành công"));
        when(financialService.getYearlyFinancialReport(2026, null))
                .thenReturn(ApiResult.success(YearlyFinancialReportResponse.builder().build(), "Thành công"));

        mvc.perform(post(BASE + "/monthly").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"month\":3,\"year\":2026}"))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/outstanding")).andExpect(status().isOk());
        mvc.perform(get(BASE + "/yearly").param("year", "2026")).andExpect(status().isOk());

        verify(financialService).generateFinancialReport(argThat(request -> request.getBlock() == null));
        verify(financialService).getOutstandingReport(null);
        verify(financialService).getYearlyFinancialReport(2026, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"month\":0,\"year\":2026}",
            "{\"month\":13,\"year\":2026}",
            "{\"month\":3,\"year\":2019}",
            "{\"month\":3,\"year\":10000}",
            "{\"year\":2026}",
            "{\"month\":3}"
    })
    void invalidMonthlyFieldsReturnBadRequestWithoutCallingService(String body) throws Exception {
        mvc.perform(post(BASE + "/monthly").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.userMessage").isNotEmpty());
        verifyNoInteractions(financialService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "", "{\"month\":\"abc\",\"year\":2026}"})
    void unreadableMonthlyBodyReturnsBadRequest(String body) throws Exception {
        mvc.perform(post(BASE + "/monthly").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
        verifyNoInteractions(financialService);
    }

    @Test
    void missingYearReturnsBadRequest() throws Exception {
        mvc.perform(get(BASE + "/yearly"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.userMessage").value("Vui lòng cung cấp tham số: year"));
        verifyNoInteractions(financialService);
    }

    @Test
    void nonNumericYearReturnsBadRequest() throws Exception {
        mvc.perform(get(BASE + "/yearly").param("year", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.userMessage").value("Tham số không hợp lệ: year"));
        verifyNoInteractions(financialService);
    }

    @Test
    void serviceValidationReturnsBadRequest() throws Exception {
        when(financialService.getYearlyFinancialReport(2019, null))
                .thenThrow(new UserMessageException("Năm phải từ 2020 đến 9999"));

        mvc.perform(get(BASE + "/yearly").param("year", "2019"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.userMessage").value("Năm phải từ 2020 đến 9999"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"monthly", "outstanding", "yearly"})
    @WithMockUser(roles = "ADMIN")
    void adminCanAccessAllReports(String endpoint) throws Exception {
        stubReport(endpoint);
        mvc.perform(reportRequest(endpoint))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true));
    }

    @ParameterizedTest
    @CsvSource({
            "RESIDENT, monthly", "RESIDENT, outstanding", "RESIDENT, yearly",
            "TECHNICIAN, monthly", "TECHNICIAN, outstanding", "TECHNICIAN, yearly",
            "MANAGER, monthly", "MANAGER, outstanding", "MANAGER, yearly"
    })
    void otherRolesCannotAccessReports(String role, String endpoint) throws Exception {
        mvc.perform(reportRequest(endpoint).with(user("other").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(financialService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"monthly", "outstanding", "yearly"})
    @WithAnonymousUser
    void unauthenticatedRequestsCannotAccessReports(String endpoint) throws Exception {
        mvc.perform(reportRequest(endpoint)).andExpect(status().is4xxClientError());
        verifyNoInteractions(financialService);
    }

    private MockHttpServletRequestBuilder reportRequest(String endpoint) {
        return switch (endpoint) {
            case "monthly" -> post(BASE + "/monthly")
                    .contentType(MediaType.APPLICATION_JSON).content(MONTHLY_REQUEST);
            case "outstanding" -> get(BASE + "/outstanding");
            case "yearly" -> get(BASE + "/yearly").param("year", "2026");
            default -> throw new IllegalArgumentException("Unknown report: " + endpoint);
        };
    }

    private void stubReport(String endpoint) {
        switch (endpoint) {
            case "monthly" -> when(financialService.generateFinancialReport(any(FinancialReportRequest.class)))
                    .thenReturn(ApiResult.success(FinancialReportResponse.builder().build(), "Thành công"));
            case "outstanding" -> when(financialService.getOutstandingReport(null))
                    .thenReturn(ApiResult.success(OutstandingReportResponse.builder().build(), "Thành công"));
            case "yearly" -> when(financialService.getYearlyFinancialReport(2026, null))
                    .thenReturn(ApiResult.success(YearlyFinancialReportResponse.builder().build(), "Thành công"));
            default -> throw new IllegalArgumentException("Unknown report: " + endpoint);
        }
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean
        IFinancialService financialService() {
            return mock(IFinancialService.class);
        }

        @Bean
        FinancialController financialController(IFinancialService financialService) {
            return new FinancialController(financialService);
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

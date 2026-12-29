package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.models.configunation.*;
import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.security.*;
import com.hungthinh.hungthinh.services.interfaces.ISePayService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {SePayControllerTest.Config.class, SecurityConfig.class, PaginationConfig.class})
@org.springframework.test.context.TestPropertySource(properties = {
        "jwt.secret=sepay-test-only-key-at-least-32-bytes", "jwt.expiration=3600000", "jwt.refresh-expiration=86400000"})
class SePayControllerTest {
    private static final String KEY = "test-only-sepay-webhook-key-32-characters-minimum";
    private static final String WEBHOOK = "/api/payments/sepay/webhook";
    private static final String BODY = """
            {"id":101,"gateway":"Vietcombank","accountNumber":"123456789","transactionDate":"2026-12-28 10:30:00",
             "code":null,"content":"HT1234567890123456","transferType":"in","transferAmount":100,"accumulated":1234}
            """;
    @Autowired WebApplicationContext context;
    @Autowired ISePayService service;
    @Autowired SePayProperties properties;
    @Autowired JwtTokenProvider jwt;
    private MockMvc mvc;
    @BeforeEach void setup() {
        reset(service, jwt);
        properties.setEnabled(true); properties.setWebhookApiKey(KEY);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @Test void authenticatedWebhookWorksWithoutJwtAndReturnsSePayAcknowledgment() throws Exception {
        mvc.perform(post(WEBHOOK).header("Authorization", "Apikey " + KEY).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated()).andExpect(content().json("{\"success\":true}"));
        verify(service).receive(argThat(request -> request.id() == 101 && request.code() == null));
        verifyNoInteractions(jwt);
    }
    @ParameterizedTest @ValueSource(strings = {"", "Apikey wrong", "Bearer fake", "Apikey "})
    void unauthenticatedOrWrongKeyCannotCreditMoneyEvenWithMalformedJson(String header) throws Exception {
        mvc.perform(post(WEBHOOK).header("Authorization", header).contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(service, jwt);
    }
    @Test void residentJwtDoesNotReplaceWebhookCredential() throws Exception {
        mvc.perform(post(WEBHOOK).with(user("resident").roles("RESIDENT")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @Test void disabledWebhookReturns503WithoutProcessing() throws Exception {
        properties.setEnabled(false);
        mvc.perform(post(WEBHOOK).header("Authorization", "Apikey " + KEY).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"null", "{}", "invalid", "[]"})
    void malformedPayloadIsNotAcknowledged(String body) throws Exception {
        mvc.perform(post(WEBHOOK).header("Authorization", "Apikey " + KEY).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"-1", "0", "0.123", "10000000000000"})
    void invalidIncomingAmountNeverReachesService(String amount) throws Exception {
        mvc.perform(post(WEBHOOK).header("Authorization", "Apikey " + KEY).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"transferAmount\":100", "\"transferAmount\":" + amount)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void databaseFailureCannotProduceSuccessfulAcknowledgment() throws Exception {
        doThrow(new IllegalStateException("simulated storage failure")).when(service).receive(any());
        mvc.perform(post(WEBHOOK).header("Authorization", "Apikey " + KEY).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isInternalServerError());
    }
    @ParameterizedTest @ValueSource(strings = {"ADMIN", "MANAGER", "ACCOUNTANT", "RESIDENT"})
    void authorizedRolesCanRequestQr(String role) throws Exception {
        when(service.createQr(eq("HD601"), any())).thenReturn(ApiResult.success(new SePayQrResponse("SEPAY", "HD601", "Vietcombank",
                "123456789", "TEST", BigDecimal.TEN, "HT1234567890123456", "https://vietqr.app/img"), "OK"));
        mvc.perform(post("/api/invoices/HD601/sepay/qr").with(user("actor").roles(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.provider").value("SEPAY"));
    }
    @Test void qrAndJournalAreNotPublicAndTechnicianCannotCreateQr() throws Exception {
        mvc.perform(post("/api/invoices/HD601/sepay/qr").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/payments/sepay/events")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/invoices/HD601/sepay/qr").with(user("tech").roles("TECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"RESIDENT", "MANAGER", "TECHNICIAN"})
    void reconciliationJournalIsOnlyForAdminAndAccountant(String role) throws Exception {
        mvc.perform(get("/api/payments/sepay/events").with(user("actor").roles(role))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void accountantCanReadPaginatedReviewEvents() throws Exception {
        when(service.getEvents(any(), any())).thenReturn(ApiResult.success(
                com.hungthinh.hungthinh.models.global.PageResponse.from(Page.empty(org.springframework.data.domain.PageRequest.of(0, 10))), "OK"));
        mvc.perform(get("/api/payments/sepay/events?status=REVIEW&page=0&size=10").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));
    }

    @Configuration @EnableWebMvc
    static class Config {
        @Bean ISePayService service() { return mock(ISePayService.class); }
        @Bean SePayProperties properties() { return new SePayProperties(); }
        @Bean JsonMapper jsonMapper() { return JsonMapper.builder().findAndAddModules().build(); }
        @Bean SePayController controller(ISePayService service, SePayProperties config, JsonMapper json,
                @org.springframework.beans.factory.annotation.Qualifier("mvcValidator") Validator validator) {
            return new SePayController(service, config, json, validator);
        }
        @Bean JwtTokenProvider jwt() { return mock(JwtTokenProvider.class); }
        @Bean UserDetailsService details() { return mock(UserDetailsService.class); }
        @Bean JwtAuthenticationFilter jwtFilter(JwtTokenProvider provider, UserDetailsService details) { return new JwtAuthenticationFilter(provider, details); }
        @Bean AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
    }
}

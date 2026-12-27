package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.controllers.*;
import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.dtos.auth.TokenResponse;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.security.*;
import com.hungthinh.hungthinh.services.implement.AuthService;
import com.hungthinh.hungthinh.services.interfaces.*;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes={RateLimitSecurityTest.Config.class,SecurityConfig.class})
@org.springframework.test.context.TestPropertySource(properties={
        "jwt.secret=rate-limit-test-key-with-at-least-32-bytes", "jwt.expiration=3600000", "jwt.refresh-expiration=86400000"})
class RateLimitSecurityTest {
    static final UUID USER_ID = UUID.fromString("17171717-1234-4321-8765-123456789012");
    static final UserPrincipal PRINCIPAL = new UserPrincipal(USER_ID,"resident","hash",List.of(new SimpleGrantedAuthority("ROLE_RESIDENT")));
    static final String LOGIN = "{\"username\":\"resident\",\"password\":\"Password-123\"}";
    static final String FEEDBACK = "{\"apartmentNumber\":\"A101\",\"title\":\"Water\",\"content\":\"No water\",\"category\":\"MAINTENANCE\"}";
    @Autowired WebApplicationContext context;
    @Autowired DistributedRateLimiter limiter;
    @Autowired AuthenticationManager authentication;
    @Autowired JwtTokenProvider jwt;
    @Autowired UserDetailsService details;
    @Autowired ITokenService tokens;
    @Autowired IFeedbackService feedback;
    MockMvc mvc;
    @BeforeEach void setup() {
        reset(limiter,authentication,jwt,details,tokens,feedback);
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(limiter.enabled()).thenReturn(true);
        when(limiter.login(anyString())).thenReturn(new DistributedRateLimiter.Decision(true,9,0));
        when(limiter.feedback(anyString())).thenReturn(new DistributedRateLimiter.Decision(true,4,0));
        when(jwt.extractUsername("valid-access")).thenReturn("resident");
        when(details.loadUserByUsername("resident")).thenReturn(PRINCIPAL);
        when(jwt.validateToken("valid-access",PRINCIPAL)).thenReturn(true);
        when(authentication.authenticate(any())).thenReturn(new UsernamePasswordAuthenticationToken(PRINCIPAL,null,PRINCIPAL.getAuthorities()));
        when(tokens.generateTokens(any())).thenReturn(TokenResponse.builder().accessToken("access").refreshToken("refresh").build());
        when(feedback.createFeedback(any())).thenReturn(ApiResult.success(UUID.randomUUID(),"OK"));
    }
    @Test void blockedLoginReturns429BeforeAuthenticationAndDoesNotTrustForwardedHeaders() throws Exception {
        when(limiter.login(anyString())).thenReturn(new DistributedRateLimiter.Decision(false,0,6));
        for(String spoofed:List.of("1.1.1.1","2.2.2.2")) {
            mvc.perform(post("/api/auth/login").with(request -> { request.setRemoteAddr("10.0.0.1"); return request; })
                    .header("X-Forwarded-For",spoofed).contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                    .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","6"));
        }
        verify(limiter,times(2)).login("10.0.0.1"); verifyNoInteractions(authentication,tokens);
    }
    @Test void allowedLoginStillAuthenticatesNormally() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").value("access"));
        verify(authentication).authenticate(any());
    }
    @Test void feedbackLimitUsesAuthenticatedUserIdAfterJwtFilterAndIgnoresApartmentChanges() throws Exception {
        when(limiter.feedback(anyString())).thenReturn(new DistributedRateLimiter.Decision(false,0,12));
        for(String apartment:List.of("A101","B202")) {
            mvc.perform(post("/api/feedbacks").header("Authorization","Bearer valid-access").contentType(MediaType.APPLICATION_JSON)
                    .content(FEEDBACK.replace("A101",apartment))).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","12"));
        }
        verify(limiter,times(2)).feedback(USER_ID.toString()); verifyNoInteractions(feedback);
    }
    @Test void permittedFeedbackRunsControllerAndService() throws Exception {
        mvc.perform(post("/api/feedbacks").header("Authorization","Bearer valid-access").contentType(MediaType.APPLICATION_JSON).content(FEEDBACK))
                .andExpect(status().isOk());
        verify(feedback).createFeedback(any()); verify(limiter).feedback(USER_ID.toString());
    }
    @Test void redisFailureRejectsProtectedOperationWith503() throws Exception {
        when(limiter.login(anyString())).thenThrow(new IllegalStateException("Redis unavailable"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After","5"));
        verifyNoInteractions(authentication,tokens);
    }
    @Test void invalidOrAbsentJwtNeverConsumesFeedbackBucket() throws Exception {
        when(jwt.extractUsername("invalid-access")).thenThrow(new MalformedJwtException("bad"));
        mvc.perform(post("/api/feedbacks").header("Authorization","Bearer invalid-access").contentType(MediaType.APPLICATION_JSON).content(FEEDBACK))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/feedbacks").contentType(MediaType.APPLICATION_JSON).content(FEEDBACK)).andExpect(status().isUnauthorized());
        verify(limiter,never()).feedback(anyString());
    }
    @Test void unrelatedReadRoutesAreNotLimited() throws Exception {
        mvc.perform(get("/api/feedbacks").header("Authorization","Bearer valid-access")).andExpect(status().isOk());
        verify(limiter,never()).login(anyString()); verify(limiter,never()).feedback(anyString());
    }
    @Configuration @EnableWebMvc
    static class Config {
        @Bean DistributedRateLimiter limiter(){return mock(DistributedRateLimiter.class);}
        @Bean ApiRateLimitFilter rateFilter(DistributedRateLimiter limiter){return new ApiRateLimitFilter(limiter);}
        @Bean JwtTokenProvider jwt(){return mock(JwtTokenProvider.class);}
        @Bean UserDetailsService details(){return mock(UserDetailsService.class);}
        @Bean JwtAuthenticationFilter jwtFilter(JwtTokenProvider jwt,UserDetailsService details){return new JwtAuthenticationFilter(jwt,details);}
        @Bean AuthenticationManager authentication(){return mock(AuthenticationManager.class);}
        @Bean AuthenticationProvider provider(){return mock(AuthenticationProvider.class);}
        @Bean ITokenService tokens(){return mock(ITokenService.class);}
        @Bean AuthService auth(){return mock(AuthService.class);}
        @Bean AuthController authController(AuthenticationManager a,ITokenService t,AuthService s){return new AuthController(a,t,s);}
        @Bean IFeedbackService feedback(){return mock(IFeedbackService.class);}
        @Bean FeedbackController feedbackController(IFeedbackService f){return new FeedbackController(f);}
        @Bean GlobalExceptionHandler errors(){return new GlobalExceptionHandler();}
    }
}

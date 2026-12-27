package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.*;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.dtos.auth.TokenResponse;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.*;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.implement.*;
import com.hungthinh.hungthinh.services.interfaces.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.*;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.test.context.support.*;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes={AccountBillingControllerTest.Config.class, SecurityConfig.class,
        com.hungthinh.hungthinh.models.configunation.PaginationConfig.class})
@WithMockUser(username="resident",roles="RESIDENT")
class AccountBillingControllerTest {
    static final Clock CLOCK=Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"),ZoneId.of("Asia/Ho_Chi_Minh"));
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired ResidentRepository residents;
    @Autowired ApartmentRepository apartments;
    @Autowired InvoiceRepository invoices;
    @Autowired PaymentRepository payments;
    @Autowired ITokenService tokens;
    @Autowired PasswordResetTokenRepository resets;
    private MockMvc mvc;
    private User resident,manager,admin,accountant;
    private Apartment home;
    private Resident profile;
    private Invoice invoice;

    @BeforeEach @SuppressWarnings("unchecked") void setup() {
        reset(users,residents,apartments,invoices,payments,tokens,resets);
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        resident=account("resident",UserRole.RESIDENT); manager=account("manager",UserRole.MANAGER);
        admin=account("admin",UserRole.ADMIN); accountant=account("accountant",UserRole.ACCOUNTANT);
        home=Apartment.builder().apartmentNumber("A101").floor(1).block("A").owner(resident).build(); home.setId(UUID.randomUUID());
        profile=Resident.builder().fullName("Resident").relationship(RelationshipType.OWNER).user(resident).apartment(home).build(); profile.setId(UUID.randomUUID());
        invoice=new Invoice(); invoice.setId(UUID.randomUUID()); invoice.setApartment(home); invoice.setInvoiceNumber("HD001");
        invoice.setMonth(12); invoice.setYear(2026); invoice.setTotalAmount(new BigDecimal("100")); invoice.setDueDate(LocalDate.now(CLOCK).plusDays(1));
        when(apartments.findById(home.getId())).thenReturn(Optional.of(home)); when(apartments.findByApartmentNumber("A101")).thenReturn(Optional.of(home));
        when(apartments.findVotingApartments(resident.getId())).thenReturn(List.of(home));
        when(residents.findById(profile.getId())).thenReturn(Optional.of(profile)); when(residents.findByApartmentId(home.getId())).thenReturn(List.of(profile));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice)); when(invoices.lockById(invoice.getId())).thenReturn(Optional.of(invoice));
        when(invoices.findByInvoiceNumber("HD001")).thenReturn(Optional.of(invoice)); when(invoices.lockByInvoiceNumber("HD001")).thenReturn(Optional.of(invoice));
        when(payments.totalPaid(invoice.getId())).thenReturn(BigDecimal.ZERO);
        when(users.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(c -> new PageImpl<>(List.of(resident),c.getArgument(1),1));
        when(apartments.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(c -> new PageImpl<>(List.of(home),c.getArgument(1),1));
        when(residents.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(c -> new PageImpl<>(List.of(profile),c.getArgument(1),1));
        when(invoices.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(c -> new PageImpl<>(List.of(invoice),c.getArgument(1),1));
    }
    private User account(String name,UserRole role) {
        User u=User.builder().username(name).password("private-password-hash").role(role).build(); u.setId(UUID.randomUUID());
        when(users.findByUsername(name)).thenReturn(Optional.of(u)); when(users.findById(u.getId())).thenReturn(Optional.of(u)); when(users.lockById(u.getId())).thenReturn(Optional.of(u)); return u;
    }
    @ParameterizedTest @ValueSource(strings={"invoice","invoice-apartment","payment-apartment","payment-invoice","resident","resident-apartment","legacy-resident","apartment","qr"})
    void guessedForeignIdentifiersReturn403(String operation) throws Exception {
        home.setOwner(manager);
        String path=switch(operation) {
            case "invoice" -> "/api/invoices/"+invoice.getId();
            case "invoice-apartment" -> "/api/admin-accountant-resident/invoices/apartment/A101";
            case "payment-apartment" -> "/api/admin-accountant-resident/payments/apartment/A101";
            case "payment-invoice" -> "/api/admin-accountant-resident/payments/invoice/HD001";
            case "resident" -> "/api/residents/"+profile.getId();
            case "resident-apartment" -> "/api/apartments/"+home.getId()+"/residents";
            case "legacy-resident" -> "/api/admin/apartments/"+home.getId()+"/residents";
            case "apartment" -> "/api/apartments/"+home.getId();
            default -> "/api/invoices/HD001/vietqr";
        };
        mvc.perform(get(path)).andExpect(status().isForbidden());
    }
    @Test void residentGetsOwnInvoiceAndMeWithoutPassword() throws Exception {
        mvc.perform(get("/api/invoices/"+invoice.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstandingAmount").value(100)).andExpect(jsonPath("$.data.payments").isArray());
        mvc.perform(get("/api/auth/me")).andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("resident"))
                .andExpect(jsonPath("$.data.apartments[0].apartmentNumber").value("A101")).andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test void apartmentPaymentHistoryUsesGetAndRejectsPostWith405() throws Exception {
        String path = "/api/admin-accountant-resident/payments/apartment/A101";
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        clearInvocations(payments);
        mvc.perform(post(path)).andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")));
        verifyNoInteractions(payments);
    }

    @ParameterizedTest @ValueSource(strings={"{}", "{\"username\":\"valid-user\",\"password\":\"short\"}", "{"})
    @WithAnonymousUser
    void registerRejectsInvalidJsonAndValidationErrors(String body) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(users, never()).save(any(User.class));
    }
    @ParameterizedTest @ValueSource(strings={"/api/users","/api/admin/users","/api/apartments","/api/admin/apartment","/api/residents","/api/admin/residents","/api/invoices"})
    void managerCanReadPaginatedListsIncludingLegacyAdminRoutes(String path) throws Exception {
        mvc.perform(get(path).with(user("manager").roles("MANAGER")).param("page","0").param("size","5").param("q","A").param("sort","createTime,desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray()).andExpect(jsonPath("$.data.size").value(5))
                .andExpect(jsonPath("$.data.totalElements").value(1)).andExpect(jsonPath("$.data.content[0].password").doesNotExist());
    }
    @Test void managerCannotCreateStaffViaUserEndpoint() throws Exception {
        mvc.perform(post("/api/users").with(user("manager").roles("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"evil\",\"password\":\"New-password-1\",\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
    }
    @Test void residentCannotConfirmReceiptsOrCancelInvoices() throws Exception {
        mvc.perform(post("/api/invoices/HD001/payments").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":100,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/invoices/"+invoice.getId()+"/cancel")).andExpect(status().isForbidden());
        verify(payments,never()).saveAndFlush(any());
    }
    @Test void accountantCanConfirmPartialReceipt() throws Exception {
        mvc.perform(post("/api/invoices/HD001/payments").with(user("accountant").roles("ACCOUNTANT"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":40,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        verify(payments).saveAndFlush(argThat(p -> p.getInvoice()==invoice && p.getAmount().compareTo(new BigDecimal("40"))==0));
    }
    @Test void accountantCanCancelUnpaidInvoice() throws Exception {
        mvc.perform(patch("/api/invoices/"+invoice.getId()+"/cancel").with(user("accountant").roles("ACCOUNTANT"))).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(InvoiceStatus.CANCELLED,invoice.getStatus());
    }
    @Test void originalInvoiceUpdateBindsIdCorrectly() throws Exception {
        mvc.perform(put("/api/admin-accountant/invoices/"+invoice.getId()).with(user("accountant").roles("ACCOUNTANT"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"dueDate\":\"2026-12-23\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(true));
        verify(invoices).lockById(invoice.getId());
    }
    @Test void publicRefreshAndResetAreAccessibleButResetIssuanceIsAdminOnly() throws Exception {
        when(tokens.refresh("refresh-value")).thenReturn(TokenResponse.builder().accessToken("new-access").refreshToken("new-refresh").build());
        mvc.perform(post("/api/auth/refresh-token").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"refresh-value\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.refreshToken").value("new-refresh"));
        mvc.perform(post("/api/auth/reset-password").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"invalid\",\"newPassword\":\"New-password-1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/users/"+resident.getId()+"/password-reset-token")).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/users/"+resident.getId()+"/password-reset-token").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").isString());
    }
    @Test void logoutUsesCurrentBearerToken() throws Exception {
        mvc.perform(post("/api/auth/logout").header("Authorization","Bearer session-access")).andExpect(status().isOk());
        verify(tokens).logout("session-access");
    }
    @ParameterizedTest @ValueSource(strings={"/api/auth/me","/api/users","/api/apartments","/api/residents","/api/invoices"})
    @WithAnonymousUser void protectedEndpointsRejectAnonymous(String path) throws Exception { mvc.perform(get(path)).andExpect(status().is4xxClientError()); }
    @ParameterizedTest @ValueSource(strings={"/api/users","/api/apartments","/api/residents","/api/invoices"})
    void sortAndPageSizesAreValidated(String path) throws Exception {
        mvc.perform(get(path).with(user("manager").roles("MANAGER")).param("sort","password,asc")).andExpect(status().isBadRequest());
        mvc.perform(get(path).with(user("manager").roles("MANAGER")).param("size","101")).andExpect(status().isBadRequest());
    }
    @Configuration @EnableWebMvc
    static class Config {
        @Bean UserRepository users(){return mock(UserRepository.class);}
        @Bean ApartmentRepository apartments(){return mock(ApartmentRepository.class);}
        @Bean ResidentRepository residents(){return mock(ResidentRepository.class);}
        @Bean InvoiceRepository invoices(){return mock(InvoiceRepository.class);}
        @Bean PaymentRepository payments(){return mock(PaymentRepository.class);}
        @Bean AuthSessionRepository sessions(){return mock(AuthSessionRepository.class);}
        @Bean PasswordResetTokenRepository resets(){return mock(PasswordResetTokenRepository.class);}
        @Bean ApartmentOwnershipHistoryRepository history(){return mock(ApartmentOwnershipHistoryRepository.class);}
        @Bean AccessPolicy access(UserRepository u,ResidentRepository r){return new AccessPolicy(u,r);}
        @Bean IUserService userService(UserRepository u,AccessPolicy a){return new UserService(u,new BCryptPasswordEncoder(4),Mappers.getMapper(UserMapper.class),a);}
        @Bean IApartmentService apartmentService(ApartmentRepository a,IUserService u,UserRepository r,AccessPolicy p,ResidentRepository residents,ApartmentOwnershipHistoryRepository h){return new ApartmentService(a,Mappers.getMapper(ApartmentMapper.class),u,r,p,residents,h,com.hungthinh.hungthinh.redis.RedisDataCache.disabled());}
        @Bean IResidentService residentService(ResidentRepository r,ApartmentRepository a,UserRepository u,AccessPolicy p){return new ResidentService(r,Mappers.getMapper(ResidentMapper.class),a,u,p);}
        @Bean IInvoiceService invoiceService(InvoiceRepository i,ApartmentRepository a,PaymentRepository p,AccessPolicy access){return new InvoiceService(i,a,p,Mappers.getMapper(PaymentMapper.class),access,CLOCK);}
        @Bean IPaymentService paymentService(PaymentRepository p,InvoiceRepository i,ApartmentRepository a,AccessPolicy access){return new PaymentService(p,i,a,Mappers.getMapper(PaymentMapper.class),access,CLOCK);}
        @Bean AuthService authService(UserRepository u,AccessPolicy a,ApartmentRepository p,AuthSessionRepository s,PasswordResetTokenRepository r){return new AuthService(u,new BCryptPasswordEncoder(4),a,p,s,r,CLOCK);}
        @Bean ITokenService tokens(){return mock(ITokenService.class);}
        @Bean AuthenticationManager authManager(){return mock(AuthenticationManager.class);}
        @Bean UserController usersController(IUserService u){return new UserController(u);}
        @Bean ApartmentController apartmentController(IApartmentService s){return new ApartmentController(s);}
        @Bean ResidentController residentController(IResidentService s){return new ResidentController(s);}
        @Bean InvoiceController invoiceController(IInvoiceService s){return new InvoiceController(s);}
        @Bean PaymentController paymentController(IPaymentService s){return new PaymentController(s);}
        @Bean AuthController authController(AuthenticationManager m,ITokenService t,AuthService a){return new AuthController(m,t,a);}
        @Bean GlobalExceptionHandler errors(){return new GlobalExceptionHandler();}
        @Bean JwtAuthenticationFilter filter(){return new JwtAuthenticationFilter(mock(JwtTokenProvider.class),mock(UserDetailsService.class));}
        @Bean AuthenticationProvider provider(){return mock(AuthenticationProvider.class);}
    }
}

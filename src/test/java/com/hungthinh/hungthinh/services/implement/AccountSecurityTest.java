package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.AdminSeeder;
import com.hungthinh.hungthinh.models.dtos.auth.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.security.*;
import com.hungthinh.hungthinh.repositories.*;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.Clock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountSecurityTest {
    private static final String SECRET = "a-test-only-key-with-at-least-32-bytes-for-jjwt";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private UserRepository users;
    private ResidentRepository residents;
    private AuthSessionRepository sessions;
    private PasswordResetTokenRepository resets;
    private JwtTokenProvider provider;
    private TokenService tokens;
    private AuthService auth;
    private User account;
    private BCryptPasswordEncoder encoder;
    private Map<UUID, AuthSession> stored;
    private com.hungthinh.hungthinh.redis.RedisTokenStore redisTokens;

    @BeforeEach void setup() throws java.io.IOException {
        users = mock(UserRepository.class); residents = mock(ResidentRepository.class);
        sessions = mock(AuthSessionRepository.class); resets = mock(PasswordResetTokenRepository.class);
        encoder = new BCryptPasswordEncoder(4);
        account = User.builder().username("resident").password(encoder.encode("Old-password-1")).role(UserRole.RESIDENT).build();
        account.setId(UUID.randomUUID());
        stored = new HashMap<>();
        when(users.findByUsername("resident")).thenReturn(Optional.of(account));
        when(users.findById(account.getId())).thenReturn(Optional.of(account));
        when(users.lockById(account.getId())).thenReturn(Optional.of(account));
        when(sessions.saveAndFlush(any(AuthSession.class))).thenAnswer(call -> {
            AuthSession s = call.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            stored.put(s.getId(), s);
            return s;
        });
        when(sessions.lockById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
        when(sessions.existsByIdAndUserIdAndRevokedFalseAndExpiresAtAfter(any(), any(), any())).thenAnswer(call -> {
            AuthSession s = stored.get(call.getArgument(0));
            return s != null && !s.isRevoked() && s.getUser().getId().equals(call.getArgument(1)) && s.getExpiresAt().isAfter(call.getArgument(2));
        });
        when(sessions.revokeAll(any())).thenAnswer(call -> { stored.values().forEach(s -> s.setRevoked(true)); return stored.size(); });
        redisTokens = mock(com.hungthinh.hungthinh.redis.RedisTokenStore.class);
        provider = new JwtTokenProvider(sessions, users, CLOCK, redisTokens);
        ReflectionTestUtils.setField(provider, "secret", SECRET);
        ReflectionTestUtils.setField(provider, "expiration", 3600000L);
        Properties configuration = new Properties();
        try (var resource = AccountSecurityTest.class.getResourceAsStream("/application.properties")) {
            configuration.load(Objects.requireNonNull(resource));
        }
        ReflectionTestUtils.setField(provider, "refreshExpiration", Long.parseLong(configuration.getProperty("jwt.refresh-expiration")));
        tokens = new TokenService(provider, sessions, users, CLOCK, redisTokens);
        auth = new AuthService(users, encoder, new AccessPolicy(users, residents), mock(ApartmentRepository.class), sessions, resets, CLOCK);
        as(account);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private UserPrincipal principal() { return new UserPrincipal(account.getId(), account.getUsername(), account.getPassword(), List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole()))); }
    private void as(User u) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u.getUsername(), null, List.of())); }

    @Test void loginPersistsOnlyRefreshHashAndSeparatesTokenTypes() {
        TokenResponse pair = tokens.generateTokens(principal());
        assertEquals("access", provider.parse(pair.getAccessToken()).get("type"));
        assertEquals("refresh", provider.parse(pair.getRefreshToken()).get("type"));
        assertTrue(provider.validateToken(pair.getAccessToken(), principal()));
        assertFalse(provider.validateToken(pair.getRefreshToken(), principal()));
        assertEquals(TokenHashes.sha256(pair.getRefreshToken()), stored.values().iterator().next().getRefreshHash());
        assertFalse(stored.values().iterator().next().getRefreshHash().contains(pair.getRefreshToken()));
        assertEquals(provider.extractExpiration(pair.getAccessToken()).getTime(), pair.getExpiresIn());
        assertEquals(Duration.ofHours(24), Duration.between(CLOCK.instant(), provider.extractExpiration(pair.getRefreshToken()).toInstant()));
    }
    @Test void refreshRotatesAndRejectsReplayOrAccessToken() {
        TokenResponse first = tokens.generateTokens(principal());
        TokenResponse next = tokens.refresh(first.getRefreshToken());
        assertNotEquals(first.getRefreshToken(), next.getRefreshToken());
        assertThrows(BadCredentialsException.class, () -> tokens.refresh(first.getRefreshToken()));
        assertThrows(BadCredentialsException.class, () -> tokens.refresh(first.getAccessToken()));
        assertTrue(provider.validateToken(next.getAccessToken(), principal()));
    }
    @Test void logoutRevokesBothTokensButLeavesOtherSessionAlive() {
        TokenResponse first = tokens.generateTokens(principal()), other = tokens.generateTokens(principal());
        tokens.logout(first.getAccessToken());
        assertFalse(provider.validateToken(first.getAccessToken(), principal()));
        assertThrows(BadCredentialsException.class, () -> tokens.refresh(first.getRefreshToken()));
        assertTrue(provider.validateToken(other.getAccessToken(), principal()));
    }
    @Test void loginAndLogoutPublishRefreshHashAndBlacklistMetadata() {
        TokenResponse pair = tokens.generateTokens(principal());
        var claims = provider.parse(pair.getAccessToken());
        UUID sid = UUID.fromString(claims.get("sid",String.class));
        verify(redisTokens).rememberAfterCommit(sid,TokenHashes.sha256(pair.getRefreshToken()),provider.extractExpiration(pair.getRefreshToken()).toInstant());
        tokens.logout(pair.getAccessToken());
        verify(redisTokens).revokeAfterCommit(sid,claims.getId(),claims.getExpiration().toInstant(),provider.extractExpiration(pair.getRefreshToken()).toInstant());
    }
    @Test void redisBlacklistDeniesAccessAndRefreshEvenWhenDatabaseSessionIsActive() {
        TokenResponse pair = tokens.generateTokens(principal());
        when(redisTokens.isBlacklisted(any(),anyString())).thenReturn(true);
        assertFalse(provider.validateToken(pair.getAccessToken(),principal()));
        assertThrows(BadCredentialsException.class,() -> tokens.refresh(pair.getRefreshToken()));
    }
    @Test void passwordChangeInvalidatesAllSessionsAndRejectsOldPassword() {
        TokenResponse pair = tokens.generateTokens(principal());
        assertThrows(UserMessageException.class, () -> auth.changePassword(new ChangePasswordRequest("incorrect", "New-password-2")));
        auth.changePassword(new ChangePasswordRequest("Old-password-1", "New-password-2"));
        assertTrue(encoder.matches("New-password-2", account.getPassword()));
        assertEquals(1, account.getTokenVersion());
        assertFalse(provider.validateToken(pair.getAccessToken(), principal()));
        assertThrows(BadCredentialsException.class, () -> tokens.refresh(pair.getRefreshToken()));
        verify(resets).invalidateAll(account.getId());
    }
    @Test void staleAuthenticatedPasswordCannotCreateNewSession() {
        var stale = principal();
        account.setPassword(encoder.encode("Changed-password-2"));
        assertThrows(BadCredentialsException.class, () -> tokens.generateTokens(stale));
        assertTrue(stored.isEmpty());
    }
    @Test void roleOrUsernameChangeInvalidatesPreviouslyIssuedTokens() {
        TokenResponse pair = tokens.generateTokens(principal());
        account.setTokenVersion(1);
        assertFalse(provider.validateToken(pair.getAccessToken(), principal()));
        assertThrows(BadCredentialsException.class, () -> tokens.refresh(pair.getRefreshToken()));
    }
    @Test void resetIsSingleUseAndRevokesSessions() {
        TokenResponse pair = tokens.generateTokens(principal());
        PasswordResetToken reset = resetFixture(CLOCK.instant().plusSeconds(900));
        auth.resetPassword(new ResetPasswordRequest("private-reset", "New-password-2"));
        assertTrue(reset.isUsed());
        assertTrue(encoder.matches("New-password-2", account.getPassword()));
        assertFalse(provider.validateToken(pair.getAccessToken(), principal()));
        assertThrows(UserMessageException.class, () -> auth.resetPassword(new ResetPasswordRequest("private-reset", "Another-password-3")));
    }
    @Test void resetExpiresExactlyAtDeadline() {
        resetFixture(CLOCK.instant());
        assertThrows(UserMessageException.class, () -> auth.resetPassword(new ResetPasswordRequest("private-reset", "New-password-2")));
        verify(users, never()).saveAndFlush(any());
    }
    private PasswordResetToken resetFixture(Instant deadline) {
        PasswordResetToken reset = new PasswordResetToken(); reset.setId(UUID.randomUUID()); reset.setUser(account); reset.setExpiresAt(deadline);
        String hash = TokenHashes.sha256("private-reset");
        when(resets.findUserIdByTokenHash(hash)).thenReturn(Optional.of(account.getId()));
        when(resets.lockByTokenHash(hash)).thenReturn(Optional.of(reset));
        return reset;
    }
    @Test void onlyAdminCanIssueResetAndOnlyHashIsStored() {
        assertThrows(AccessDeniedException.class, () -> auth.issuePasswordReset(account.getId()));
        account.setRole(UserRole.ADMIN);
        var response = auth.issuePasswordReset(account.getId()).getData();
        assertEquals(CLOCK.instant().plusSeconds(900), response.expiresAt());
        verify(resets).saveAndFlush(argThat(token -> token.getTokenHash().equals(TokenHashes.sha256(response.token())) && token.getIssuedBy() == account));
    }
    @ParameterizedTest @ValueSource(strings={"", "short", "        ", "ááááááááááááááááááááááááááááááááááááá"})
    void passwordRulesAccountForBcryptByteLimit(String password) { assertThrows(UserMessageException.class, () -> AuthService.validatePassword(password)); }

    @ParameterizedTest @ValueSource(strings={"malformed", "refresh", "revoked", "expired", "legacy"})
    void invalidBearerReturns401RatherThan500(String scenario) throws Exception {
        TokenResponse pair = tokens.generateTokens(principal());
        String bearer = switch (scenario) {
            case "malformed" -> "bad.jwt";
            case "refresh" -> pair.getRefreshToken();
            case "revoked" -> { tokens.logout(pair.getAccessToken()); yield pair.getAccessToken(); }
            case "expired" -> Jwts.builder().setSubject("resident").setExpiration(Date.from(CLOCK.instant().minusSeconds(1)))
                    .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
            default -> Jwts.builder().setSubject("resident").setExpiration(Date.from(CLOCK.instant().plusSeconds(600)))
                    .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
        };
        SecurityContextHolder.clearContext();
        UserDetailsService details = mock(UserDetailsService.class); when(details.loadUserByUsername("resident")).thenReturn(principal());
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(provider, details);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me"); request.setServletPath("/api/auth/me"); request.addHeader("Authorization", "Bearer " + bearer);
        MockHttpServletResponse response = new MockHttpServletResponse(); MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(401, response.getStatus()); assertNull(chain.getRequest());
    }
    @Test void refreshEndpointIgnoresExpiredAccessHeader() throws Exception {
        var filter = new JwtAuthenticationFilter(provider, mock(UserDetailsService.class));
        var request = new MockHttpServletRequest("POST", "/api/auth/refresh-token"); request.setServletPath("/api/auth/refresh-token"); request.addHeader("Authorization", "Bearer expired");
        var chain = new MockFilterChain(); filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
    }
    @ParameterizedTest @ValueSource(strings={"existing", "create", "collision", "missing-password", "disabled"})
    void bootstrapIsIdempotentAndNeverPromotesExistingUsers(String scenario) {
        AdminSeeder seed = new AdminSeeder(users, encoder);
        ReflectionTestUtils.setField(seed, "enabled", !scenario.equals("disabled"));
        ReflectionTestUtils.setField(seed, "username", "admin");
        ReflectionTestUtils.setField(seed, "password", scenario.equals("missing-password") ? "" : "Bootstrap-password-1");
        when(users.existsByRole(UserRole.ADMIN)).thenReturn(scenario.equals("existing"));
        when(users.existsByUsername("admin")).thenReturn(scenario.equals("collision"));
        if (Set.of("collision","missing-password").contains(scenario)) assertThrows(IllegalStateException.class, () -> seed.run(null));
        else assertDoesNotThrow(() -> seed.run(null));
        if (scenario.equals("create")) verify(users).saveAndFlush(argThat(u -> u.getRole() == UserRole.ADMIN && encoder.matches("Bootstrap-password-1",u.getPassword())));
        else verify(users, never()).saveAndFlush(any());
    }
}

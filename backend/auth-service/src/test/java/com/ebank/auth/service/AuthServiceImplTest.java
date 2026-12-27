package com.ebank.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebank.auth.config.JwtProperties;
import com.ebank.auth.config.LoginPolicyProperties;
import com.ebank.auth.domain.RefreshToken;
import com.ebank.auth.domain.Role;
import com.ebank.auth.domain.User;
import com.ebank.auth.dto.LoginRequest;
import com.ebank.auth.dto.RegisterRequest;
import com.ebank.auth.dto.TokenResponse;
import com.ebank.auth.mapper.UserMapper;
import com.ebank.auth.repository.RefreshTokenRepository;
import com.ebank.auth.repository.UserRepository;
import com.ebank.common.error.ApiException;
import com.ebank.common.error.ConflictException;
import com.ebank.common.error.UnauthorizedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String PASSWORD = "Str0ng-Passw0rd!";

    @Mock UserRepository users;
    @Mock RefreshTokenRepository refreshTokens;
    @Mock AccessTokenService accessTokens;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // fast for tests
    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthServiceImpl(users, refreshTokens, encoder, accessTokens, new UserMapper(),
                new JwtProperties(null, null, Duration.ofMinutes(15), Duration.ofDays(7), false),
                new LoginPolicyProperties(3, Duration.ofMinutes(15)), Clock.fixed(NOW, ZoneOffset.UTC));
        when(accessTokens.issue(any())).thenReturn("access.jwt.token");
        when(accessTokens.accessTokenTtlSeconds()).thenReturn(900L);
        when(accessTokens.refreshTokenTtlSeconds()).thenReturn(604800L);
        when(refreshTokens.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private User existingUser() {
        return new User("asha@example.com", encoder.encode(PASSWORD), "Asha Rao", null, Role.CUSTOMER);
    }

    @Nested
    class Register {

        @Test
        void hashesPasswordNormalisesEmailAndAlwaysCreatesCustomer() {
            when(users.existsByEmail("asha@example.com")).thenReturn(false);
            when(users.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            var response = service.register(new RegisterRequest("  Asha@Example.COM ", PASSWORD, "Asha Rao", null));

            ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
            verify(users).saveAndFlush(saved.capture());
            assertThat(saved.getValue().getEmail()).isEqualTo("asha@example.com");
            assertThat(saved.getValue().getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
            assertThat(encoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
            assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
            assertThat(response.role()).isEqualTo("CUSTOMER");
        }

        @Test
        void rejectsDuplicateEmail() {
            when(users.existsByEmail("asha@example.com")).thenReturn(true);

            assertThatThrownBy(() -> service.register(new RegisterRequest("asha@example.com", PASSWORD, "Asha Rao", null)))
                    .isInstanceOf(ConflictException.class)
                    .extracting(e -> ((ApiException) e).getCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
            verify(users, never()).saveAndFlush(any());
        }

        @Test
        void concurrentDuplicateCaughtByUniqueIndexIsAlsoAConflict() {
            when(users.existsByEmail(anyString())).thenReturn(false);
            when(users.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_users_email"));

            assertThatThrownBy(() -> service.register(new RegisterRequest("asha@example.com", PASSWORD, "Asha Rao", null)))
                    .isInstanceOf(ConflictException.class);
        }
    }

    @Nested
    class Login {

        @Test
        void successIssuesAccessAndRefreshTokens() {
            User user = existingUser();
            when(users.findByEmail("asha@example.com")).thenReturn(Optional.of(user));

            TokenResponse tokens = service.login(new LoginRequest("ASHA@example.com", PASSWORD));

            assertThat(tokens.accessToken()).isEqualTo("access.jwt.token");
            assertThat(tokens.tokenType()).isEqualTo("Bearer");
            assertThat(tokens.refreshToken()).hasSizeGreaterThanOrEqualTo(43);
            ArgumentCaptor<RefreshToken> stored = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokens).save(stored.capture());
            assertThat(stored.getValue().getTokenHash()).isEqualTo(RefreshTokens.hash(tokens.refreshToken()))
                    .isNotEqualTo(tokens.refreshToken()); // only the hash is stored
            assertThat(stored.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
            assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        }

        @Test
        void unknownEmailAndWrongPasswordGiveTheSameError() {
            when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
            User user = existingUser();
            when(users.findByEmail("asha@example.com")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", PASSWORD)))
                    .isInstanceOf(UnauthorizedException.class)
                    .hasMessage(AuthServiceImpl.INVALID_CREDENTIALS_MESSAGE);
            assertThatThrownBy(() -> service.login(new LoginRequest("asha@example.com", "Wrong-Passw0rd!")))
                    .isInstanceOf(UnauthorizedException.class)
                    .hasMessage(AuthServiceImpl.INVALID_CREDENTIALS_MESSAGE);
        }

        @Test
        void locksAccountAfterMaxFailedAttemptsEvenForTheCorrectPassword() {
            User user = existingUser();
            when(users.findByEmail("asha@example.com")).thenReturn(Optional.of(user));

            for (int i = 0; i < 3; i++) {
                assertThatThrownBy(() -> service.login(new LoginRequest("asha@example.com", "Wrong-Passw0rd!")))
                        .isInstanceOf(UnauthorizedException.class);
            }

            assertThat(user.getLockedUntil()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
            assertThatThrownBy(() -> service.login(new LoginRequest("asha@example.com", PASSWORD)))
                    .isInstanceOf(UnauthorizedException.class);
            verify(accessTokens, never()).issue(any());
        }
    }

    @Nested
    class Refresh {

        @Test
        void rotatesTheRefreshTokenWithinTheSameFamily() {
            User user = existingUser();
            UUID family = UUID.randomUUID();
            RefreshToken current = new RefreshToken(user, RefreshTokens.hash("old-token"), family, NOW.plusSeconds(3600), NOW);
            when(refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash("old-token"))).thenReturn(Optional.of(current));

            TokenResponse tokens = service.refresh("old-token");

            ArgumentCaptor<RefreshToken> next = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokens).save(next.capture());
            assertThat(next.getValue().getFamilyId()).isEqualTo(family);
            assertThat(current.getRevokedAt()).isEqualTo(NOW);
            assertThat(current.getReplacedById()).isEqualTo(next.getValue().getId());
            assertThat(tokens.refreshToken()).isNotEqualTo("old-token");
        }

        @Test
        void reusingARotatedTokenRevokesTheWholeFamily() {
            User user = existingUser();
            UUID family = UUID.randomUUID();
            RefreshToken rotated = new RefreshToken(user, RefreshTokens.hash("old-token"), family, NOW.plusSeconds(3600), NOW);
            rotated.revoke(NOW.minusSeconds(10), UUID.randomUUID());
            when(refreshTokens.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(rotated));

            assertThatThrownBy(() -> service.refresh("old-token"))
                    .isInstanceOf(UnauthorizedException.class)
                    .extracting(e -> ((ApiException) e).getCode()).isEqualTo("REFRESH_TOKEN_REUSED");
            verify(refreshTokens).revokeFamily(eq(family), eq(NOW));
            verify(accessTokens, never()).issue(any());
        }

        @Test
        void expiredOrUnknownTokensAreRejected() {
            User user = existingUser();
            RefreshToken expired = new RefreshToken(user, RefreshTokens.hash("expired"), UUID.randomUUID(),
                    NOW.minusSeconds(1), NOW.minusSeconds(3600));
            when(refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash("expired"))).thenReturn(Optional.of(expired));
            when(refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash("unknown"))).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.refresh("expired")).isInstanceOf(UnauthorizedException.class);
            assertThatThrownBy(() -> service.refresh("unknown")).isInstanceOf(UnauthorizedException.class);
        }
    }

    @Nested
    class Logout {

        @Test
        void revokesOnlyTheCallersOwnSession() {
            User owner = existingUser();
            UUID family = UUID.randomUUID();
            RefreshToken token = new RefreshToken(owner, RefreshTokens.hash("rt"), family, NOW.plusSeconds(60), NOW);
            when(refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash("rt"))).thenReturn(Optional.of(token));

            service.logout(UUID.randomUUID(), "rt"); // someone else
            verify(refreshTokens, never()).revokeFamily(any(), any());

            service.logout(owner.getId(), "rt");
            verify(refreshTokens).revokeFamily(family, NOW);
        }
    }
}

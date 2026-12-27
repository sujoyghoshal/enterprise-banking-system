package com.ebank.auth.service;

import com.ebank.auth.config.JwtProperties;
import com.ebank.auth.config.LoginPolicyProperties;
import com.ebank.auth.domain.RefreshToken;
import com.ebank.auth.domain.Role;
import com.ebank.auth.domain.User;
import com.ebank.auth.domain.UserStatus;
import com.ebank.auth.dto.LoginRequest;
import com.ebank.auth.dto.RegisterRequest;
import com.ebank.auth.dto.TokenResponse;
import com.ebank.auth.dto.UserResponse;
import com.ebank.auth.mapper.UserMapper;
import com.ebank.auth.repository.RefreshTokenRepository;
import com.ebank.auth.repository.UserRepository;
import com.ebank.common.error.ConflictException;
import com.ebank.common.error.NotFoundException;
import com.ebank.common.error.UnauthorizedException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);
    static final String INVALID_CREDENTIALS_MESSAGE =
            "Invalid email or password. After repeated failures the account is locked for a short time.";

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final UserMapper mapper;
    private final JwtProperties jwtProps;
    private final LoginPolicyProperties loginPolicy;
    private final Clock clock;
    /** Hash of a random value: compared against when the email is unknown, so timing does not reveal accounts. */
    private final String dummyHash;

    public AuthServiceImpl(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                           AccessTokenService accessTokens, UserMapper mapper, JwtProperties jwtProps,
                           LoginPolicyProperties loginPolicy, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.mapper = mapper;
        this.jwtProps = jwtProps;
        this.loginPolicy = loginPolicy;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName().strip(),
                StringUtils.hasText(request.phone()) ? request.phone() : null, Role.CUSTOMER);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException race) { // two registrations with the same email at once
            throw emailTaken();
        }
        log.info("Customer registered (userId={})", user.getId());
        return mapper.toResponse(user);
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class) // failed-attempt counter must be saved
    public TokenResponse login(LoginRequest request) {
        Instant now = clock.instant();
        User user = users.findByEmail(normalizeEmail(request.email())).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw invalidCredentials();
        }
        boolean passwordOk = passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (user.isLocked(now)) {
            log.warn("Login refused: account locked (userId={})", user.getId());
            throw invalidCredentials();
        }
        if (!passwordOk) {
            user.registerFailedLogin(loginPolicy.maxFailedAttempts(), loginPolicy.lockDuration(), now);
            log.warn("Login failed (userId={}, lockedUntil={})", user.getId(), user.getLockedUntil());
            throw invalidCredentials();
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw invalidCredentials();
        }
        user.registerSuccessfulLogin(now);
        log.info("Login succeeded (userId={})", user.getId());
        return issueTokens(user, UUID.randomUUID(), now, null);
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class) // family revocation must be saved
    public TokenResponse refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken current = refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash(rawRefreshToken))
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));
        if (current.getRevokedAt() != null) {
            // A rotated token was used again: it may have been stolen. Kill every token of this login.
            int revoked = refreshTokens.revokeFamily(current.getFamilyId(), now);
            log.warn("Refresh token reuse detected (userId={}, revokedTokens={})", current.getUser().getId(), revoked);
            throw new UnauthorizedException("REFRESH_TOKEN_REUSED",
                    "Refresh token was already used. Please log in again.");
        }
        if (!current.isActive(now)) {
            throw new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token has expired. Please log in again.");
        }
        User user = current.getUser();
        if (user.getStatus() != UserStatus.ACTIVE) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is invalid");
        }
        return issueTokens(user, current.getFamilyId(), now, current);
    }

    @Override
    @Transactional
    public void logout(UUID userId, String rawRefreshToken) {
        refreshTokens.findByTokenHashForUpdate(RefreshTokens.hash(rawRefreshToken))
                .filter(t -> t.getUser().getId().equals(userId)) // cannot log out someone else's session
                .ifPresent(t -> {
                    refreshTokens.revokeFamily(t.getFamilyId(), clock.instant());
                    log.info("Logout: session revoked (userId={})", userId);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse currentUser(UUID userId) {
        return users.findById(userId).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "User not found"));
    }

    private TokenResponse issueTokens(User user, UUID familyId, Instant now, RefreshToken rotated) {
        String rawRefresh = RefreshTokens.newToken();
        RefreshToken next = new RefreshToken(user, RefreshTokens.hash(rawRefresh), familyId,
                now.plus(jwtProps.refreshTokenTtl()), now);
        refreshTokens.save(next);
        if (rotated != null) {
            rotated.revoke(now, next.getId());
        }
        return new TokenResponse(accessTokens.issue(user), "Bearer", accessTokens.accessTokenTtlSeconds(), rawRefresh,
                accessTokens.refreshTokenTtlSeconds(), mapper.toResponse(user));
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static ConflictException emailTaken() {
        return new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists");
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("INVALID_CREDENTIALS", INVALID_CREDENTIALS_MESSAGE);
    }
}

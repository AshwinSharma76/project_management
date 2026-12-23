package com.example.project_management_backend.feature.auth.service.impl;

import com.example.project_management_backend.common.exception.TooManyRequestsException;
import com.example.project_management_backend.common.exception.UnauthorizedException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.JwtService;
import com.example.project_management_backend.common.util.Sha256;
import com.example.project_management_backend.feature.auth.dto.LoginRequest;
import com.example.project_management_backend.feature.auth.dto.MeResponse;
import com.example.project_management_backend.feature.auth.dto.TokenResponse;
import com.example.project_management_backend.feature.auth.entity.RefreshToken;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.auth.service.AuthService;
import com.example.project_management_backend.feature.auth.service.LoginLockService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final String BAD_CREDENTIALS = "Wrong username or password";
    private static final String BAD_REFRESH_TOKEN = "Session expired. Please log in again.";

    private final SecureRandom random = new SecureRandom();
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginLockService loginLockService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentActorProvider currentActorProvider;
    private final Duration refreshTokenLifetime;
    private final String unknownUserHash;

    public AuthServiceImpl(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
            LoginLockService loginLockService,
            PasswordEncoder passwordEncoder, JwtService jwtService, CurrentActorProvider currentActorProvider,
            @Value("${app.jwt.refresh-token-lifetime}") Duration refreshTokenLifetime) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.loginLockService = loginLockService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentActorProvider = currentActorProvider;
        this.refreshTokenLifetime = refreshTokenLifetime;
        this.unknownUserHash = passwordEncoder.encode("no such user");
    }

    /** A wrong attempt must stay counted, so it does not roll back. */
    @Transactional(noRollbackFor = {UnauthorizedException.class, TooManyRequestsException.class})
    @Override
    public TokenResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByUsernameOrEmail(request.username());
        String lockKey = loginLockService.requireUnlocked(found.map(User::getId).orElse(null), request.username());
        // Always compare a hash, so the response time does not reveal whether the username exists.
        boolean passwordMatches = passwordEncoder.matches(
                request.password(), found.map(User::getPasswordHash).orElse(unknownUserHash));
        if (found.isEmpty() || !passwordMatches) {
            log.warn("Login failed: {}",
                    found.map(u -> "wrong password, userId=" + u.getId()).orElse("unknown username"));
            loginLockService.addFailure(lockKey);
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        User user = found.get();
        if (!user.canSignIn()) {
            log.warn("Login refused, account or role is deactivated: userId={}", user.getId());
            throw new AccessDeniedException("Your account or role is deactivated");
        }
        loginLockService.clear(lockKey);
        refreshTokenRepository.deleteExpiredOfUser(user.getId(), Instant.now());
        log.info("Login: userId={}", user.getId());
        return issueTokens(user.getId());
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    @Override
    public TokenResponse refresh(String refreshToken) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(Sha256.hex(refreshToken))
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new UnauthorizedException(BAD_REFRESH_TOKEN));
        Long userId = stored.getUser().getId();
        if (refreshTokenRepository.revoke(stored.getId()) == 0) {
            refreshTokenRepository.revokeAllOfUser(userId);
            log.warn("Used refresh token presented again, all sessions ended: userId={}", userId);
            throw new UnauthorizedException(BAD_REFRESH_TOKEN);
        }
        if (userRepository.findWithRoleById(userId).filter(User::canSignIn).isEmpty()) {
            throw new UnauthorizedException(BAD_REFRESH_TOKEN);
        }
        return issueTokens(userId);
    }

    @Transactional
    @Override
    public void logout(String refreshToken) {
        refreshTokenRepository.findByTokenHash(Sha256.hex(refreshToken))
                .ifPresent(t -> {
                    Long userId = t.getUser().getId();
                    refreshTokenRepository.revoke(t.getId());
                    log.info("Logout: userId={}", userId);
                });
    }

    @Transactional(readOnly = true)
    @Override
    public MeResponse me() {
        Actor actor = currentActorProvider.current();
        return MeResponse.from(userRepository.findWithRoleById(actor.userId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<Actor> authenticate(String accessToken) {
        return jwtService.readUserId(accessToken)
                .flatMap(userRepository::findWithRoleById)
                .filter(User::canSignIn)
                .map(Actor::from);
    }

    private TokenResponse issueTokens(Long userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(new RefreshToken(userRepository.getReferenceById(userId),
                Sha256.hex(refreshToken), Instant.now().plus(refreshTokenLifetime)));
        return new TokenResponse(jwtService.createAccessToken(userId), refreshToken, "Bearer",
                jwtService.accessTokenSeconds());
    }
}

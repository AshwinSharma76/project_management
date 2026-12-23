package com.example.project_management_backend.auth;

import com.example.project_management_backend.access.Actor;
import com.example.project_management_backend.access.CurrentActorProvider;
import com.example.project_management_backend.common.UnauthorizedException;
import com.example.project_management_backend.user.User;
import com.example.project_management_backend.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AuthService {

    private static final String BAD_CREDENTIALS = "Wrong username or password";
    private static final String BAD_REFRESH_TOKEN = "Session expired. Please log in again.";

    private final SecureRandom random = new SecureRandom();
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentActorProvider currentActorProvider;
    private final Duration refreshTokenLifetime;
    private final String unknownUserHash;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder, JwtService jwtService, CurrentActorProvider currentActorProvider,
            @Value("${app.jwt.refresh-token-lifetime}") Duration refreshTokenLifetime) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentActorProvider = currentActorProvider;
        this.refreshTokenLifetime = refreshTokenLifetime;
        this.unknownUserHash = passwordEncoder.encode("no such user");
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByUsernameOrEmail(request.username());
        // Always compare a hash, so the response time does not reveal whether the username exists.
        boolean passwordMatches = passwordEncoder.matches(
                request.password(), found.map(User::getPasswordHash).orElse(unknownUserHash));
        if (found.isEmpty() || !passwordMatches) {
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        User user = found.get();
        if (!user.canSignIn()) {
            throw new AccessDeniedException("Your account or role is deactivated");
        }
        refreshTokenRepository.deleteExpiredOfUser(user.getId(), Instant.now());
        log.info("Login: userId={}", user.getId());
        return issueTokens(user.getId());
    }

    /** Each refresh token works once. Seeing a used one again means it was stolen, so every session is ended. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public TokenResponse refresh(String refreshToken) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(sha256(refreshToken))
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

    /** Succeeds for unknown tokens too: the caller is logged out either way. */
    @Transactional
    public void logout(String refreshToken) {
        refreshTokenRepository.findByTokenHash(sha256(refreshToken))
                .ifPresent(t -> refreshTokenRepository.revoke(t.getId()));
    }

    @Transactional(readOnly = true)
    public MeResponse me() {
        Actor actor = currentActorProvider.current();
        return MeResponse.from(userRepository.findWithRoleById(actor.userId()).orElseThrow());
    }

    /** Used by the security filter on every request with a token. */
    @Transactional(readOnly = true)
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
                sha256(refreshToken), Instant.now().plus(refreshTokenLifetime)));
        return new TokenResponse(jwtService.createAccessToken(userId), refreshToken, "Bearer",
                jwtService.accessTokenSeconds());
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

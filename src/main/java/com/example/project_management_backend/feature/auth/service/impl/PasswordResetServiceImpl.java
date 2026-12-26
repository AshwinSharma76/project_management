package com.example.project_management_backend.feature.auth.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ServiceUnavailableException;
import com.example.project_management_backend.common.exception.TooManyRequestsException;
import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.auth.dto.ResetPasswordWithOtpRequest;
import com.example.project_management_backend.feature.auth.entity.PasswordResetOtp;
import com.example.project_management_backend.feature.auth.repository.PasswordResetOtpRepository;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.auth.service.LoginLockService;
import com.example.project_management_backend.feature.auth.service.PasswordResetService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final int MAX_WRONG_ATTEMPTS = 5;
    // Together with the attempts above: at most 50 guesses a day among a million OTPs
    private static final int MAX_PER_HOUR = 5;
    private static final int MAX_PER_DAY = 10;

    private final SecureRandom random = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordResetOtpRepository otpRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginLockService loginLockService;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final CurrentActorProvider currentActorProvider;
    private final TransactionTemplate transaction;
    private final TaskExecutor otpExecutor;
    private final Duration otpLifetime;
    private final Duration responseTime;
    private final String unknownOtpHash;

    public PasswordResetServiceImpl(UserRepository userRepository, PasswordResetOtpRepository otpRepository,
            RefreshTokenRepository refreshTokenRepository, LoginLockService loginLockService,
            PasswordEncoder passwordEncoder, MailService mailService,
            CurrentActorProvider currentActorProvider, TransactionTemplate transaction,
            @Qualifier("otpExecutor") TaskExecutor otpExecutor,
            @Value("${app.password-reset.otp-lifetime}") Duration otpLifetime,
            @Value("${app.password-reset.response-time}") Duration responseTime) {
        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.loginLockService = loginLockService;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.currentActorProvider = currentActorProvider;
        this.transaction = transaction;
        this.otpExecutor = otpExecutor;
        this.otpLifetime = otpLifetime;
        this.responseTime = responseTime;
        this.unknownOtpHash = passwordEncoder.encode("no such otp");
    }

    private record IssuedOtp(Long userId, String fullName, String email, String otp) {
    }

    /** Not transactional as a whole: a slow mail server must not hold a database connection. */
    @Override
    public void requestOtp(String email) {
        if (!isAvailable()) {
            throw new ServiceUnavailableException(
                    "Password reset by email is not set up. Ask an administrator to reset your password.");
        }
        requireWorkingMailServer();
        Instant answerAt = Instant.now().plus(responseTime);
        IssuedOtp issued = transaction.execute(status -> issueOtpFor(email).orElse(null));
        if (issued != null) {
            sendInBackground(issued);
        }
        waitUntil(answerAt);
    }

    private void sendInBackground(IssuedOtp issued) {
        String requestId = MDC.get(RequestLoggingFilter.REQUEST_ID);
        try {
            otpExecutor.execute(() -> {
                MDC.put(RequestLoggingFilter.REQUEST_ID, requestId);
                try {
                    sendOtp(issued);
                } finally {
                    MDC.remove(RequestLoggingFilter.REQUEST_ID);
                }
            });
        } catch (TaskRejectedException e) {
            // Not told to the client: only known addresses get this far, so the answer would reveal that this is one
            log.error("Password OTP not sent, too many are waiting: userId={}", issued.userId());
        }
    }

    /** Before an OTP is created, because every one counts towards the limit of the user. */
    private void requireWorkingMailServer() {
        mailService.pausedFor().ifPresent(wait -> {
            throw new ServiceUnavailableException(
                    "Emails cannot be sent right now. Please try again in a moment.", wait);
        });
    }

    @Override
    public boolean isAvailable() {
        return mailService.isConfigured();
    }

    /** The user is known, so problems are told, and the answer waits until the email is on its way. */
    @Override
    public String requestOwnOtp() {
        Long userId = currentActorProvider.current().userId();
        if (!isAvailable()) {
            throw new ServiceUnavailableException("No email account is set up on the server");
        }
        requireWorkingMailServer();
        IssuedOtp issued = transaction.execute(status ->
                issueOtp(userRepository.findById(userId).orElseThrow()).orElse(null));
        if (issued == null) {
            throw new TooManyRequestsException("Too many OTPs. Please try again later.");
        }
        if (!sendOtp(issued)) {
            throw new ServiceUnavailableException("The email could not be sent. Please try again later.");
        }
        return issued.email().replaceFirst("(?<=^.).*(?=@)", "***");
    }

    /** In the background, so that a slow mail server does not delay the answer for known addresses only. */
    private boolean sendOtp(IssuedOtp issued) {
        try {
            mailService.send(issued.email(), "Your OTP to reset your password", """
                    Hello %s,

                    your OTP to set a new password is: %s

                    It is valid for %d minutes and works once.
                    If you did not ask for it, ignore this email. Your password stays as it is.
                    """.formatted(issued.fullName(), issued.otp(), otpLifetime.toMinutes()));
            log.info("Password OTP sent: userId={}", issued.userId());
            return true;
        } catch (RuntimeException e) {
            // After a forgotten password nobody waits for the result, so whatever goes wrong must be logged here
            log.error("Password OTP email failed: userId={}", issued.userId(), e);
            return false;
        }
    }

    private Optional<IssuedOtp> issueOtpFor(String email) {
        Optional<User> found = findActiveUser(email);
        if (found.isEmpty()) {
            log.info("Password reset OTP requested for an unknown or inactive account");
            return Optional.empty();
        }
        return issueOtp(found.get());
    }

    /** @return empty when the user asked too often */
    private Optional<IssuedOtp> issueOtp(User user) {
        userRepository.lock(user.getId()); // parallel requests are counted one by one
        Instant now = Instant.now();
        Instant dayAgo = now.minus(Duration.ofDays(1));
        otpRepository.deleteOlderThan(user.getId(), dayAgo);
        if (otpRepository.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(Duration.ofHours(1))) >= MAX_PER_HOUR
                || otpRepository.countByUserIdAndCreatedAtAfter(user.getId(), dayAgo) >= MAX_PER_DAY) {
            log.warn("Too many password reset OTPs requested: userId={}", user.getId());
            return Optional.empty();
        }
        String otp = "%06d".formatted(random.nextInt(1_000_000));
        otpRepository.save(new PasswordResetOtp(user, passwordEncoder.encode(otp), now, now.plus(otpLifetime)));
        return Optional.of(new IssuedOtp(user.getId(), user.getFullName(), user.getEmail(), otp));
    }

    /** A wrong attempt must stay counted, so it does not roll back. */
    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void resetPassword(ResetPasswordWithOtpRequest request) {
        User user = verify(findActiveUser(request.email()), request.otp());
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);
        refreshTokenRepository.revokeAllOfUser(user.getId());
        loginLockService.unlock(user.getId());
        log.info("Password reset by OTP: userId={}", user.getId());
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void useOtp(User user, String otp) {
        verify(Optional.of(user), otp);
    }

    private User verify(Optional<User> owner, String otp) {
        Optional<PasswordResetOtp> usable = owner
                .flatMap(u -> otpRepository.findFirstByUserIdOrderByIdDesc(u.getId()))
                .filter(o -> o.getExpiresAt().isAfter(Instant.now()))
                .filter(o -> o.getWrongAttempts() < MAX_WRONG_ATTEMPTS);
        // Always compare a hash, so the response time does not reveal whether there is an OTP
        boolean matches = passwordEncoder.matches(
                otp, usable.map(PasswordResetOtp::getOtpHash).orElse(unknownOtpHash));
        if (usable.isEmpty() || !matches) {
            usable.ifPresent(PasswordResetOtp::addWrongAttempt);
            log.warn("Password reset refused: {}", usable.map(o -> "wrong OTP, attempt " + o.getWrongAttempts()
                    + ", userId=" + o.getUser().getId()).orElse("no valid OTP"));
            throw new BadRequestException("The OTP is wrong or has expired");
        }
        User user = usable.get().getUser();
        otpRepository.deleteAllOfUser(user.getId());
        return user;
    }

    private Optional<User> findActiveUser(String email) {
        return userRepository.findByUsernameOrEmail(email)
                .filter(u -> u.getEmail().equalsIgnoreCase(email))
                .filter(User::canSignIn);
    }

    /** Creating an OTP takes time. Answering equally late for unknown addresses hides which ones exist. */
    private static void waitUntil(Instant time) {
        try {
            Thread.sleep(Math.max(0, Duration.between(Instant.now(), time).toMillis()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

package devPilot.backend.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailCodeService {
    private static final String CHALLENGE_KEY = EmailCodeService.class.getName() + ".challenge";
    private static final String LAST_SENT_KEY = EmailCodeService.class.getName() + ".lastSent";
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    private static final Duration RESEND_WAIT = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;

    private final JavaMailSender mailSender;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentMap<String, Long> lastIssuedByEmail = new ConcurrentHashMap<>();
    private final AtomicInteger issueCount = new AtomicInteger();

    @Value("${app.email.from}")
    private String fromAddress;

    public String issue(HttpServletRequest request, UUID userId, String email) {
        HttpSession session = request.getSession(true);
        long now = System.currentTimeMillis();
        String normalizedEmail = email.toLowerCase(java.util.Locale.ROOT);
        Long lastSent = (Long) session.getAttribute(LAST_SENT_KEY);
        if (lastSent != null && now - lastSent < RESEND_WAIT.toMillis()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait before requesting another code.");
        }
        reserveEmailSend(normalizedEmail, now);

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);
        Challenge challenge = new Challenge(
                userId,
                email,
                HexFormat.of().formatHex(salt),
                HexFormat.of().formatHex(hash(salt, code)),
                now + CODE_LIFETIME.toMillis(),
                0);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("Your DevPilot sign-in code");
        message.setText("Your DevPilot sign-in code is " + code
                + ". It expires in 10 minutes. If you did not request this code, you can ignore this email.");
        try {
            mailSender.send(message);
        } catch (RuntimeException ex) {
            lastIssuedByEmail.remove(normalizedEmail, now);
            throw ex;
        }

        session.setAttribute(CHALLENGE_KEY, challenge);
        session.setAttribute(LAST_SENT_KEY, now);
        return maskEmail(email);
    }

    private void reserveEmailSend(String email, long now) {
        Long previous = lastIssuedByEmail.putIfAbsent(email, now);
        if (previous != null) {
            if (now - previous < RESEND_WAIT.toMillis()) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait before requesting another code.");
            }
            if (!lastIssuedByEmail.replace(email, previous, now)) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait before requesting another code.");
            }
        }
        if (issueCount.incrementAndGet() % 256 == 0) {
            long cutoff = now - RESEND_WAIT.toMillis();
            lastIssuedByEmail.entrySet().removeIf(entry -> entry.getValue() < cutoff);
        }
    }

    public UUID verify(HttpServletRequest request, String submittedCode) {
        HttpSession session = request.getSession(false);
        Challenge challenge = session == null ? null : (Challenge) session.getAttribute(CHALLENGE_KEY);
        if (challenge == null || System.currentTimeMillis() > challenge.expiresAt()) {
            clearChallenge(session);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The code expired. Sign in again.");
        }
        if (challenge.attempts() >= MAX_ATTEMPTS) {
            clearChallenge(session);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many incorrect codes. Sign in again to request a new code.");
        }

        byte[] salt = HexFormat.of().parseHex(challenge.salt());
        byte[] expected = HexFormat.of().parseHex(challenge.codeHash());
        byte[] actual = hash(salt, submittedCode == null ? "" : submittedCode.trim());
        if (!MessageDigest.isEqual(expected, actual)) {
            session.setAttribute(CHALLENGE_KEY, challenge.withAttempts(challenge.attempts() + 1));
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That code is incorrect.");
        }

        session.removeAttribute(CHALLENGE_KEY);
        session.removeAttribute(LAST_SENT_KEY);
        return challenge.userId();
    }

    public String pendingEmail(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Challenge challenge = session == null ? null : (Challenge) session.getAttribute(CHALLENGE_KEY);
        if (challenge == null || System.currentTimeMillis() > challenge.expiresAt()) {
            clearChallenge(session);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No active email code challenge.");
        }
        return maskEmail(challenge.email());
    }

    private static byte[] hash(byte[] salt, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return digest.digest(code.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not verify email code.", ex);
        }
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***" + email.substring(Math.max(0, at));
        return email.charAt(0) + "***" + email.substring(at - 1);
    }

    private static void clearChallenge(HttpSession session) {
        if (session != null) {
            session.removeAttribute(CHALLENGE_KEY);
            session.removeAttribute(LAST_SENT_KEY);
        }
    }

    private record Challenge(UUID userId, String email, String salt, String codeHash,
            long expiresAt, int attempts) {
        Challenge withAttempts(int count) {
            return new Challenge(userId, email, salt, codeHash, expiresAt, count);
        }
    }
}

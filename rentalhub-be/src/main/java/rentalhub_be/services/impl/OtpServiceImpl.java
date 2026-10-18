package rentalhub_be.services.impl;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.dto.otp.AccountCreationPayload;
import rentalhub_be.dto.otp.ChangeEmailPayload;
import rentalhub_be.dto.otp.ChangePasswordPayload;
import rentalhub_be.dto.otp.OtpPurpose;
import rentalhub_be.dto.otp.OtpSession;
import rentalhub_be.dto.otp.ResetPasswordPayload;
import rentalhub_be.entities.LoginOtpToken;
import rentalhub_be.repository.LoginOtpTokenRepository;
import rentalhub_be.services.OtpService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class OtpServiceImpl implements OtpService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final LoginOtpTokenRepository otpTokenRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final SecretKeySpec hmacKey;

    @Value("${app.otp.expiration-minutes:5}")
    private int otpExpirationMinutes;

    @Value("${app.otp.max-attempts:5}")
    private int otpMaxAttempts;

    @Value("${app.otp.max-generation-attempts:20}")
    private int otpMaxGenerationAttempts;

    public OtpServiceImpl(LoginOtpTokenRepository otpTokenRepository, ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            @Value("${app.otp.hmac-secret}") String hmacSecret) {
        this.otpTokenRepository = otpTokenRepository;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.hmacKey = new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Override
    @Transactional
    public OtpSession issue(OtpPurpose purpose, String target, Object payload) {
        otpTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        otpTokenRepository.findByPurposeAndTarget(purpose.name(), target)
                .forEach(old -> otpTokenRepository.delete(old));

        String tempToken = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(otpExpirationMinutes);
        String payloadJson = toJson(payload);

        String otpCode = null;
        for (int attempt = 0; attempt < otpMaxGenerationAttempts; attempt++) {
            String candidate = generateCode();
            int inserted = otpTokenRepository.insertIfOtpUnique(purpose.name(), target, payloadJson,
                    hash(candidate), tempToken, expiresAt);
            if (inserted == 1) {
                otpCode = candidate;
                break;
            }
        }
        if (otpCode == null) {
            throw new AppException(ErrorCode.AUTH_OTP_GENERATION_FAILED,
                    "Không thể tạo mã xác minh lúc này. Vui lòng thử lại.", HttpStatus.SERVICE_UNAVAILABLE);
        }

        return new OtpSession(tempToken, otpCode);
    }

    @Override
    public Optional<OtpSession> findFirst(OtpPurpose purpose, String target) {
        return otpTokenRepository.findByPurposeAndTarget(purpose.name(), target)
                .stream()
                .findFirst()
                .map(this::toSession);
    }

    @Override
    public Object verify(OtpPurpose purpose, String tempToken, String otpCode, String retryHint) {
        LoginOtpToken token = otpTokenRepository.findByTempToken(tempToken)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                        "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST));

        if (!purpose.name().equals(token.getPurpose())) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }

        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            transactionTemplate.executeWithoutResult(
                    status -> otpTokenRepository.deleteByTempToken(tempToken));
            throw new AppException(ErrorCode.AUTH_OTP_EXPIRED, expiredMessage(retryHint),
                    HttpStatus.BAD_REQUEST);
        }
        if (token.getAttemptCount() >= otpMaxAttempts) {
            transactionTemplate.executeWithoutResult(
                    status -> otpTokenRepository.deleteByTempToken(tempToken));
            throw new AppException(ErrorCode.AUTH_OTP_MAX_ATTEMPTS, exceededMessage(retryHint),
                    HttpStatus.TOO_MANY_REQUESTS);
        }
        if (!MessageDigest.isEqual(token.getOtpKeyHash(), hash(otpCode))) {
            int attempts = token.getAttemptCount() + 1;
            transactionTemplate.executeWithoutResult(
                    status -> otpTokenRepository.incrementAttempts(tempToken, otpMaxAttempts));
            int remaining = Math.max(otpMaxAttempts - attempts, 0);
            throw new AppException(ErrorCode.AUTH_OTP_INCORRECT,
                    "OTP không đúng. Còn " + remaining + " lần thử.", HttpStatus.BAD_REQUEST);
        }

        return readPayload(token);
    }

    @Override
    @Transactional
    public String resend(OtpPurpose purpose, String tempToken) {
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(otpExpirationMinutes);
        for (int attempt = 0; attempt < otpMaxGenerationAttempts; attempt++) {
            String candidate = generateCode();
            int updated = otpTokenRepository.refreshOtp(tempToken, purpose.name(), hash(candidate), expiresAt);
            if (updated == 1) {
                return candidate;
            }
        }
        if (otpTokenRepository.findByTempToken(tempToken).isEmpty()) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_NOT_FOUND, "Không tìm thấy phiên OTP",
                    HttpStatus.NOT_FOUND);
        }
        throw new AppException(ErrorCode.AUTH_OTP_GENERATION_FAILED,
                "Không thể tạo mã xác minh lúc này. Vui lòng thử lại.", HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Override
    @Transactional
    public void consume(String tempToken) {
        int deleted = otpTokenRepository.deleteByTempToken(tempToken);
        if (deleted == 0) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
    }

    private String expiredMessage(String retryHint) {
        return "OTP đã hết hạn"
                + (retryHint == null || retryHint.isBlank() ? "" : ". " + retryHint);
    }

    private String exceededMessage(String retryHint) {
        return "Vượt quá số lần thử"
                + (retryHint == null || retryHint.isBlank() ? "" : ". " + retryHint);
    }

    private String generateCode() {
        return "%06d".formatted(RANDOM.nextInt(1_000_000));
    }

    private byte[] hash(String otpCode) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            return mac.doFinal(otpCode.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException exception) {
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể tạo mã xác minh",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String toJson(Object payload) {
        if (payload == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không lưu được phiên OTP",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private Object readPayload(LoginOtpToken token) {
        if (token.getPayload() == null || token.getPayload().isBlank()) {
            return null;
        }
        OtpPurpose purpose;
        try {
            purpose = OtpPurpose.valueOf(token.getPurpose());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
        try {
            return switch (purpose) {
                case REGISTER, USER_CREATION -> objectMapper.readValue(token.getPayload(),
                        AccountCreationPayload.class);
                case RESET_PASSWORD -> objectMapper.readValue(token.getPayload(), ResetPasswordPayload.class);
                case EMAIL_CHANGE -> objectMapper.readValue(token.getPayload(), ChangeEmailPayload.class);
                case CHANGE_PASSWORD -> objectMapper.readValue(token.getPayload(), ChangePasswordPayload.class);
            };
        } catch (JacksonException exception) {
            throw new AppException(ErrorCode.AUTH_OTP_SESSION_INVALID,
                    "Phiên OTP không hợp lệ hoặc không tồn tại", HttpStatus.BAD_REQUEST);
        }
    }

    private OtpSession toSession(LoginOtpToken token) {
        return new OtpSession(token.getTempToken(), null);
    }

    @Override
    public OtpSession resendByTarget(OtpPurpose purpose, String target, String notFoundMessage) {
        OtpSession session = findFirst(purpose, target)
                .orElseThrow(() -> new AppException(
                        ErrorCode.AUTH_OTP_SESSION_NOT_FOUND,
                        notFoundMessage,
                        HttpStatus.NOT_FOUND));

        String otpCode = resend(purpose, session.tempToken());
        return new OtpSession(session.tempToken(), otpCode);
    }
}

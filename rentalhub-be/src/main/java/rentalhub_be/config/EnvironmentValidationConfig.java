package rentalhub_be.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;

@Component
@Order(1)
public class EnvironmentValidationConfig implements ApplicationRunner {

    private static final String[] REQUIRED_PROPERTIES = {
            "DB_URL", "DB_USERNAME", "DB_PASSWORD", "MAIL_USERNAME", "MAIL_PASSWORD", "OTP_HMAC_SECRET", "JWT_SECRET",
            "ADMIN_USERNAME", "ADMIN_EMAIL", "ADMIN_PASSWORD"
    };

    private final Environment environment;

    public EnvironmentValidationConfig(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String property : REQUIRED_PROPERTIES) {
            String value = environment.getProperty(property);
            if (value == null || value.isBlank()) {
                throw new AppException(ErrorCode.ENV_VALIDATION_FAILED,
                        property + " chưa được cấu hình trong .env", HttpStatus.INTERNAL_SERVER_ERROR);
            }
        }

        ensureSecretLength("OTP_HMAC_SECRET");
        ensureSecretLength("JWT_SECRET");
    }

    private void ensureSecretLength(String property) {
        String value = environment.getProperty(property);
        if (value.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new AppException(ErrorCode.ENV_VALIDATION_FAILED,
                    property + " phải dài ít nhất 32 bytes", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}

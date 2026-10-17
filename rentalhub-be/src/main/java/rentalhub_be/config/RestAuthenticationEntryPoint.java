package rentalhub_be.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.ErrorResponse;
import tools.jackson.databind.ObjectMapper;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    public static final String AUTH_ERROR_ATTRIBUTE = "rentalhub.authErrorCode";

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        String errorCode = (String) request.getAttribute(AUTH_ERROR_ATTRIBUTE);
        if (errorCode == null) {
            errorCode = ErrorCode.AUTH_UNAUTHORIZED;
        }
        String message = switch (errorCode) {
            case ErrorCode.AUTH_TOKEN_EXPIRED -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";
            case ErrorCode.AUTH_TOKEN_INVALID -> "Token không hợp lệ.";
            default -> "Vui lòng đăng nhập để tiếp tục.";
        };
        ErrorResponse body = new ErrorResponse(HttpServletResponse.SC_UNAUTHORIZED, "Chưa xác thực", errorCode,
                message);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }
}

package rentalhub_be.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Bật chạy nền cho các tác vụ không cần chặn phản hồi API (ví dụ: gửi email OTP). */
@Configuration
@EnableAsync
public class AsyncConfig {
}

package rentalhub_be.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import rentalhub_be.services.impl.LocalImageStorageClient;

/** Phục vụ ảnh lưu cục bộ tại {@code /uploads/**}. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LocalImageStorageClient localStorageClient;

    public WebConfig(LocalImageStorageClient localStorageClient) {
        this.localStorageClient = localStorageClient;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = localStorageClient.rootDir().toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }
}

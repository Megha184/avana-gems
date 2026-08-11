package com.avnagems.api.config;

import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves admin-uploaded media (see {@code MediaController}) at {@code /media/**} from the
 * local {@code avna.media.dir} folder. In production this path is typically fronted by Nginx
 * or replaced by object storage; for local/dev it is served directly from disk.
 */
@Configuration
public class MediaResourceConfig implements WebMvcConfigurer {

    private final String dir;

    public MediaResourceConfig(@Value("${avna.media.dir:./media}") String dir) {
        this.dir = dir;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path abs = Paths.get(dir).toAbsolutePath().normalize();
        registry.addResourceHandler("/media/**")
                .addResourceLocations("file:" + abs + "/");
    }
}

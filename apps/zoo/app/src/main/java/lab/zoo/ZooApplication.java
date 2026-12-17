package lab.zoo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.cache.annotation.EnableCaching;

/**
 * Zoo monolith. Packaged as a WAR and deployed to the external Tomcat tier
 * (see docs/decisions/0006-java-stack.md). {@link #main} exists for local runs.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableCaching
public class ZooApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(ZooApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(ZooApplication.class, args);
    }
}

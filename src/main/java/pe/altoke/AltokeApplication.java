package pe.altoke;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AltokeApplication {
    public static void main(String[] args) {
        SpringApplication.run(AltokeApplication.class, args);
    }
}

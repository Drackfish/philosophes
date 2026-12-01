package fr.philosophes.philosopher;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // enregistre PhilosopherProperties
public class PhilosopherApplication {

    public static void main(String[] args) {
        // conteneur Spring : scan @Component/@Bean, new + câblage des beans, puis start() des SmartLifecycle
        SpringApplication.run(PhilosopherApplication.class, args);
    }
}

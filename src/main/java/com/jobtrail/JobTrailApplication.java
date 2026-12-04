package com.jobtrail;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// We log users in with our own JWT code, so we turn off Spring's default in-memory user.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class JobTrailApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobTrailApplication.class, args);
    }
}

package com.evalart.franchises;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FranchisesApplication {

    public static void main(String[] args) {
        SpringApplication.run(FranchisesApplication.class, args);
    }
}

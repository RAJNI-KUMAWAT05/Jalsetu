package com.jalsetu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JalSetuBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(JalSetuBackendApplication.class, args);
    }
}

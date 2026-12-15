package com.pulso;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PulsoBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(PulsoBackendApplication.class, args);
    }
}

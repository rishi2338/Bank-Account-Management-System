package com.rishi.bank;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class BankWebApplication {
    public static void main(String[] args) {
        SpringApplication.run(BankWebApplication.class, args);
    }

    @Bean
    CommandLineRunner initializeBankDatabase() {
        return args -> {
            if ((System.getenv("TIDB_HOST") == null || System.getenv("TIDB_HOST").isBlank())
                    && (System.getenv("DB_URL") == null || System.getenv("DB_URL").isBlank())) {
                throw new IllegalStateException("Configure TIDB_HOST, TIDB_DATABASE, TIDB_USER and TIDB_PASSWORD before starting the web application.");
            }
            Database.initialize();
        };
    }
}

package com.benudhar.securetransfer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BankingPaymentApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankingPaymentApplication.class, args);
    }
}

package com.claimpilot.coverage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.claimpilot")
public class CoverageApplication {
    public static void main(String[] args) { SpringApplication.run(CoverageApplication.class, args); }
}

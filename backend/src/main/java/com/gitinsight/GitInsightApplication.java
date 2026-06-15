package com.gitinsight;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class GitInsightApplication {
    public static void main(String[] args) {
        SpringApplication.run(GitInsightApplication.class, args);
    }
}

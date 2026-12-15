package com.bookclub.game;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BookClubGameApplication {
    public static void main(String[] args) {
        SpringApplication.run(BookClubGameApplication.class, args);
    }
}

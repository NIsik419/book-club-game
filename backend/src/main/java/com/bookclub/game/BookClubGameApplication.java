package com.bookclub.game;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BookClubGameApplication {
    public static void main(String[] args) {
        if (java.util.Arrays.asList(args).contains("--library.import=true")) {
            // 게임 서버를 띄우지 않고 정보나루 데이터만 DB 에 채우고 끝냄
            System.exit(com.bookclub.game.book.library.db.LibraryImportApplication.run(args));
        }
        SpringApplication.run(BookClubGameApplication.class, args);
    }
}

package com.bookclub.game.book.library;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/** LIBRARY_PROVIDER=data4library 로 켰을 때 서버가 뜨는지 (생성자가 둘이라 @Autowired 가 빠지면 기동 실패했음) */
@SpringBootTest(properties = {"library.provider=data4library", "library.api-key=", "book.provider=stub", "llm.provider=stub"})
@ActiveProfiles("test")
class LibraryProviderBootTest {

    @Autowired
    LibraryClient libraryClient;

    @Test
    void 정보나루_모드로_기동된다() {
        assertThat(libraryClient).isInstanceOf(HttpLibraryClient.class);
    }
}

package com.bookclub.game.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cloudflare Pages 에 올린 프론트(다른 주소)에서 오는 요청을 허용하는지 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "llm.provider=stub",
        "cors.allowed-origins=https://book-club-game.pages.dev, https://*.book-club-game.pages.dev/"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsTest {

    @Autowired
    MockMvc mvc;

    @Test
    void Pages_주소와_미리보기_주소는_허용() throws Exception {
        for (String origin : new String[]{"https://book-club-game.pages.dev", "https://abc123.book-club-game.pages.dev"}) {
            mvc.perform(options("/api/me")
                            .header("Origin", origin)
                            .header("Access-Control-Request-Method", "GET")
                            .header("Access-Control-Request-Headers", "authorization,content-type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
    }

    @Test
    void 모르는_주소는_거절() throws Exception {
        mvc.perform(options("/api/me")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}

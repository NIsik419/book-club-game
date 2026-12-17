package com.bookclub.game.config;

import com.bookclub.game.auth.JwtTokenProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretRequiredTest {

    @Test
    void 비었거나_치환_안_된_값이면_시작_실패() {
        for (String secret : new String[]{null, "", "   ", "${JWT_SECRET}"}) {
            assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties(secret, 60)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_SECRET");
        }
    }
}

package com.bookclub.game.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.HealthContributorRegistry;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActuatorExposureTest {

    @Autowired MockMvc mvc;
    @Autowired HealthContributorRegistry registry;

    @Test
    void 헬스는_로그인_없이_상태만() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}", true));
    }

    @Test
    void 헬스에는_DB도_외부_API도_없음() {
        assertThat(registry.stream().map(c -> c.getName())).containsExactly("ping");
    }

    @Test
    void 다른_액추에이터_주소는_막힘() throws Exception {
        for (String path : new String[]{"/actuator", "/actuator/env", "/actuator/info", "/actuator/metrics"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }
}

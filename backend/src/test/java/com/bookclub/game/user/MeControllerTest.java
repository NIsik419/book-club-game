package com.bookclub.game.user;

import com.bookclub.game.auth.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtTokenProvider jwtProvider;

    private User createUser() {
        return userRepository.saveAndFlush(new User("nick-" + UUID.randomUUID() + "@test.local", "hashed", "신입"));
    }

    @Test
    void updateNickname_trimsAndSavesValidNickname() throws Exception {
        User user = createUser();
        String token = jwtProvider.createAccessToken(user.getId(), user.getEmail());

        mockMvc.perform(patch("/api/me/nickname")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"  책벌레지민  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("책벌레지민"));

        assertThat(userRepository.findById(user.getId()).orElseThrow().getNickname()).isEqualTo("책벌레지민");
    }

    @Test
    void updateNickname_rejectsEmptyOrBlank() throws Exception {
        User user = createUser();
        String token = jwtProvider.createAccessToken(user.getId(), user.getEmail());

        mockMvc.perform(patch("/api/me/nickname")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));
    }

    @Test
    void updateNickname_rejectsTooShortOrTooLong() throws Exception {
        User user = createUser();
        String token = jwtProvider.createAccessToken(user.getId(), user.getEmail());

        mockMvc.perform(patch("/api/me/nickname")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"가\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));

        mockMvc.perform(patch("/api/me/nickname")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"열세글자닉네임은너무길어요\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));
    }
}

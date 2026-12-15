package com.bookclub.game.auth;

import com.bookclub.game.auth.AuthDtos.LoginRequest;
import com.bookclub.game.auth.AuthDtos.SignupRequest;
import com.bookclub.game.auth.AuthDtos.TokenResponse;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.heroine.HeroineService;
import com.bookclub.game.user.User;
import com.bookclub.game.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final HeroineService heroineService;

    @Transactional
    public TokenResponse signup(SignupRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw ApiException.conflict("EMAIL_TAKEN", "이미 가입된 이메일이에요.");
        }
        User user = userRepository.save(
                new User(request.email(), passwordEncoder.encode(request.password()), request.nickname()));
        // 히로인 상태 행 만들기 + 서하 부장 기본 해금/메인 지정
        heroineService.initializeFor(user);
        return issue(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("bad credentials"));
        return issue(user);
    }

    private TokenResponse issue(User user) {
        return new TokenResponse(tokenProvider.createAccessToken(user.getId(), user.getEmail()),
                user.getId(), user.getNickname());
    }
}

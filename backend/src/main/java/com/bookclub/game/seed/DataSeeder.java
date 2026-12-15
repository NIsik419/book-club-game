package com.bookclub.game.seed;

import com.bookclub.game.genre.Genre;
import com.bookclub.game.genre.GenreCategoryMapping;
import com.bookclub.game.genre.GenreCategoryMappingRepository;
import com.bookclub.game.genre.GenreRepository;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.HeroineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 장르 8개, 알라딘 카테고리 매핑, 히로인 8명 시드. 장르 테이블이 비어 있을 때만 넣음.
 * 이름 미정 히로인 3명은 (가칭) 이름이라 정해지면 여기 + 프론트 이미지 폴더만 바꾸면 됨.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private final GenreRepository genreRepository;
    private final GenreCategoryMappingRepository mappingRepository;
    private final HeroineRepository heroineRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (genreRepository.count() > 0) {
            return;
        }
        Map<String, Genre> g = seedGenres();
        seedMappings(g);
        seedHeroines(g);
        log.info("seeded {} genres, {} mappings, {} heroines",
                genreRepository.count(), mappingRepository.count(), heroineRepository.count());
    }

    private Map<String, Genre> seedGenres() {
        List<Genre> genres = List.of(
                new Genre("LITERATURE", "문학·고전", "부장이 아끼는 고전 문학", "소설", "#8b5e3c", 1),
                new Genre("MYSTERY", "추리", "범인은 이 안에 있다… 추리 소설을 읽어 보자", "추리", "#4a5a8a", 2),
                new Genre("SF_FANTASY", "SF·판타지", "별과 마법 사이 어딘가", "과학소설", "#d0679a", 3),
                new Genre("ESSAY_POETRY", "에세이·시", "조용한 문장을 좋아하는 누군가", "에세이", "#6aa37a", 4),
                new Genre("HUMANITIES_SCIENCE", "인문·과학", "질문이 많은 사람에게 끌린대", "과학", "#3f8fa6", 5),
                new Genre("HISTORY_ART", "역사·예술", "오래된 그림과 연표를 사랑하는 부원", "역사", "#b08a3e", 6),
                new Genre("SUBCULTURE", "만화·라노벨·웹소설", "동아리방 구석, 만화책 탑 뒤에…", "만화", "#9b6fd1", 7),
                new Genre("BUSINESS_SELFHELP", "경제경영·자기계발", "다이어리가 빼곡한 계획파", "자기계발", "#c9733c", 8)
        );
        Map<String, Genre> byCode = new LinkedHashMap<>();
        genreRepository.saveAll(genres).forEach(genre -> byCode.put(genre.getCode(), genre));
        return byCode;
    }

    /** 가장 긴 접두사가 이김. 소설 전체는 문학으로 받고, 추리·SF·판타지·시는 더 긴 접두사로 빼냄 */
    private void seedMappings(Map<String, Genre> g) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("국내도서>소설/시/희곡", "LITERATURE");
        m.put("국내도서>고전", "LITERATURE");
        m.put("외국도서>Fiction", "LITERATURE");
        m.put("국내도서>소설/시/희곡>추리/미스터리소설", "MYSTERY");
        m.put("국내도서>소설/시/희곡>과학소설(SF)", "SF_FANTASY");
        m.put("국내도서>소설/시/희곡>판타지/환상문학", "SF_FANTASY");
        m.put("국내도서>소설/시/희곡>시", "ESSAY_POETRY");
        m.put("국내도서>에세이", "ESSAY_POETRY");
        m.put("국내도서>인문학", "HUMANITIES_SCIENCE");
        m.put("국내도서>과학", "HUMANITIES_SCIENCE");
        m.put("국내도서>사회과학", "HUMANITIES_SCIENCE");
        m.put("국내도서>역사", "HISTORY_ART");
        m.put("국내도서>예술/대중문화", "HISTORY_ART");
        m.put("국내도서>만화", "SUBCULTURE");
        m.put("국내도서>라이트 노벨", "SUBCULTURE");
        m.put("국내도서>장르소설", "SUBCULTURE");
        m.put("국내도서>경제경영", "BUSINESS_SELFHELP");
        m.put("국내도서>자기계발", "BUSINESS_SELFHELP");
        m.forEach((prefix, code) -> mappingRepository.save(new GenreCategoryMapping(prefix, g.get(code))));
    }

    private void seedHeroines(Map<String, Genre> g) {
        heroineRepository.saveAll(List.of(
                new Heroine("seoha", "윤서하", "부장", g.get("LITERATURE"),
                        "늘 실눈으로 웃는 다정한 언니 같은 부장. 느긋하지만 책 얘기엔 진심. 고전 문학을 사랑함.",
                        "오늘은 어떤 책이랑 같이 왔어?",
                        """
                        서하|어서 와, 신입! 독서 동아리에 온 걸 환영해.
                        서하|나는 부장 윤서하. 고전 문학을 제일 좋아해.
                        서하|우리 부원들은 다들 좋아하는 장르가 달라. 그 장르 책을 읽다 보면 자연스럽게 친해질 거야.
                        """, true, 1),
                new Heroine("chaerin", "한채린", null, g.get("MYSTERY"),
                        "논리적이고 날카로운 추리 소설 마니아. 상대를 관찰하고 추리하는 걸 즐김.",
                        "흠… 오늘 너, 뭔가 숨기는 게 있지?",
                        """
                        ???|잠깐. 너, 그 책 반납일 지났지?
                        채린|…농담이야. 책 고르는 손을 보면 대충 알 수 있거든.
                        채린|한채린. 추리 소설 담당이야. 다음 사건(책)도 같이 풀어 보자고.
                        """, false, 2),
                new Heroine("ara", "서아라", null, g.get("SF_FANTASY"),
                        "핑크머리에 장난기 많은 SF·판타지 덕후. 텐션이 높고 까불지만 상상력이 풍부함.",
                        "야야, 오늘 외계인 나오는 책 읽을래?",
                        """
                        ???|우와! 신입이다, 신입!
                        아라|나 서아라! SF랑 판타지라면 뭐든 물어봐. 우주 끝까지 같이 가 줄게!
                        아라|아, 이 은하 표지 책? 내 최애야. 빌려줄까? 헤헤.
                        """, false, 3),
                new Heroine("jiwoo", "민지우", null, g.get("ESSAY_POETRY"),
                        "수줍음 많고 조용한 에세이·시 담당. 말수는 적지만 문장 하나하나를 소중히 여김.",
                        "저, 저기… 오늘 읽은 문장 중에 좋은 거 있었어요?",
                        """
                        ???|아… 죄, 죄송해요. 여기 앉으시는 줄 몰랐어요.
                        지우|민지우예요. 에세이랑 시를… 좋아해요.
                        지우|좋은 문장 찾으면, 저한테도 알려 줄래요?
                        """, false, 4),
                new Heroine("soeun", "백소은", null, g.get("HUMANITIES_SCIENCE"),
                        "쿨데레. 인문·과학 담당으로 말투는 건조하지만 은근히 챙겨 줌.",
                        "…왔어? 앉아. 오늘 읽을 거 정했어?",
                        """
                        ???|그 책, 3장부터 읽어도 돼. 앞부분은 배경 설명이라.
                        소은|백소은. 인문이랑 과학 담당.
                        소은|…딱히 도와주려던 건 아니야. 궁금한 거 있으면 물어보든가.
                        """, false, 5),
                new Heroine("history", "(가칭) 역사예술 부원", null, g.get("HISTORY_ART"),
                        "[이름·성격 미정] 역사와 예술을 좋아하는 부원.",
                        "[미정] 로비 대사",
                        """
                        ???|[첫 만남 스토리 미정]
                        """, false, 6),
                new Heroine("otaku", "(가칭) 오타쿠 부원", null, g.get("SUBCULTURE"),
                        "[이름 미정] 만화·라노벨·웹소설 덕후. 평소엔 피곤해 보이다가 좋아하는 얘기만 나오면 눈이 반짝임.",
                        "[미정] 로비 대사",
                        """
                        ???|[첫 만남 스토리 미정]
                        """, false, 7),
                new Heroine("business", "(가칭) 경제경영 부원", null, g.get("BUSINESS_SELFHELP"),
                        "[이름·성격 미정] 경제경영·자기계발 담당 계획파 부원.",
                        "[미정] 로비 대사",
                        """
                        ???|[첫 만남 스토리 미정]
                        """, false, 8)
        ));
    }
}

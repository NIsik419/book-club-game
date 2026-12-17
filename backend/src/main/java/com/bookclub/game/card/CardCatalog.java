package com.bookclub.game.card;

import com.bookclub.game.affection.AffectionStage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 카드 목록 (코드에 고정). 부원마다 1~5단계에 한 장씩, 총 5장.
 * 채린은 전용 문구, 나머지는 그림·문구가 나오기 전까지 공용 문구.
 * 그림이 정해지면 art 경로만 바꾸면 됨.
 */
@Component
public class CardCatalog {

    public static final List<String> HEROINES =
            List.of("seoha", "chaerin", "ara", "jiwoo", "soeun", "history", "otaku", "business");

    /** 단계 1~5 공용 제목·대사 (전용 카드가 없는 부원용) */
    private static final String[][] COMMON = {
            {"동아리방의 오후", "오늘도 왔네. 자리 맡아 뒀어."},
            {"추천 메모", "다음 책은 내가 골라 줄게. 기대해도 돼."},
            {"서점 나들이", "여기 오면 시간 가는 줄 모르겠어. 너도 그렇지?"},
            {"단둘의 동아리방", "다들 갔네. …조금만 더 얘기하다 갈래?"},
            {"너에게 건네는 책", "이 책, 너한테 제일 먼저 주고 싶었어."},
    };

    private static final String CHAERIN_STAND = "/assets/heroines/chaerin/standing.webp";
    private static final String CHAERIN_CG = "/assets/heroines/chaerin/unlock.webp";

    private final Map<String, CardDefinition> byCode = new LinkedHashMap<>();

    public CardCatalog() {
        for (String heroine : HEROINES) {
            if (heroine.equals("chaerin")) {
                add(heroine, 1, "관찰 개시", "흠, 또 왔네. 네 독서 패턴, 슬슬 보이기 시작했어.", CHAERIN_STAND);
                add(heroine, 2, "추리 노트", "다음 책은 내가 골라 줄게. 결말은 절대 먼저 말 안 해.", CHAERIN_STAND);
                add(heroine, 3, "서점의 탐정", "이 서점 추리 코너 동선은 다 외웠어. 따라와.", null);
                add(heroine, 4, "단서는 너", "요즘 제일 궁금한 미스터리가 하나 있어. …너야.", null);
                add(heroine, 5, "마지막 페이지", "트릭은 다 풀었어. 남은 건 네 대답 하나뿐이야.", CHAERIN_CG);
            } else {
                for (int stage = 1; stage <= 5; stage++) {
                    add(heroine, stage, COMMON[stage - 1][0], COMMON[stage - 1][1], null);
                }
            }
        }
    }

    private void add(String heroine, int stage, String title, String quote, String art) {
        CardRarity rarity = AffectionStage.byNumber(stage).cardRarity();
        String code = code(heroine, stage);
        byCode.put(code, new CardDefinition(code, heroine, stage, rarity, title, quote, art));
    }

    public static String code(String heroineCode, int stage) {
        return heroineCode + "-" + stage;
    }

    public List<CardDefinition> all() {
        return List.copyOf(byCode.values());
    }

    public Optional<CardDefinition> find(String code) {
        return Optional.ofNullable(byCode.get(code));
    }

    /** 이 부원이 이 단계에 도달하면 받는 카드 */
    public Optional<CardDefinition> forStage(String heroineCode, int stage) {
        return find(code(heroineCode, stage));
    }

    /** 그 부원의 카드 중 stage 이하 전부 (낮은 단계부터) */
    public List<CardDefinition> upTo(String heroineCode, int stage) {
        List<CardDefinition> result = new ArrayList<>();
        for (int s = 1; s <= stage; s++) forStage(heroineCode, s).ifPresent(result::add);
        result.sort(Comparator.comparingInt(CardDefinition::stage));
        return result;
    }
}

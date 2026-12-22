package com.bookclub.game.book.debate;

import java.util.List;

/**
 * 책 카드에 덧붙이는 토론거리. 모든 주장은 자료(위키 발췌·서점 소개글)에 실제로 있는 문구(evidence)를 달고 있고,
 * 그 문구가 어디서 나왔는지(source)는 모델 말이 아니라 {@link DebateCardGenerator} 가 찾아 적는다.
 *
 * @param bookType novel | manga | nonfiction
 */
public record DebateCard(String bookType, List<Claim> themes, List<Axis> axes, List<Misreading> misreadings,
                         List<Anchor> anchors) {

    public static final String PLOT = "줄거리";

    /** 스포일러 등급. 모르는 값은 ENDING 으로 본다 */
    public enum Spoiler { NONE, MID, ENDING }

    public record Claim(String text, String evidence, String source) {
    }

    public record Axis(String question, Spoiler spoiler, Claim pro, Claim con) {
    }

    public record Misreading(String misreading, Spoiler spoiler, Claim correction) {
    }

    /** @param kind relation | scene | ending | arc | concept */
    public record Anchor(String kind, Spoiler spoiler, Claim claim) {
    }

    public DebateCard {
        themes = themes == null ? List.of() : List.copyOf(themes);
        axes = axes == null ? List.of() : List.copyOf(axes);
        misreadings = misreadings == null ? List.of() : List.copyOf(misreadings);
        anchors = anchors == null ? List.of() : List.copyOf(anchors);
    }

    /**
     * 채팅용: 상대가 다 읽었다는 보장이 없어서 스포일러 등급이 있거나 줄거리 섹션에서 나온 항목, 결말 앵커는 뺀다.
     * (등급은 모델이 매긴 값이라 출처 조건을 한 번 더 건다)
     */
    public DebateCard spoilerFree() {
        return new DebateCard(bookType,
                themes.stream().filter(DebateCard::safe).toList(),
                axes.stream().filter(a -> a.spoiler() == Spoiler.NONE && safe(a.pro()) && safe(a.con())).toList(),
                misreadings.stream().filter(m -> m.spoiler() == Spoiler.NONE && safe(m.correction())).toList(),
                anchors.stream().filter(a -> a.spoiler() == Spoiler.NONE && !"ending".equals(a.kind()) && safe(a.claim())).toList());
    }

    private static boolean safe(Claim c) {
        return !PLOT.equals(c.source());
    }
}

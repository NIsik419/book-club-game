package com.bookclub.game.book.debate;

import java.util.List;

/**
 * 책 카드에 덧붙이는 토론거리. 모든 주장은 자료(위키 발췌·서점 소개글)에 실제로 있는 문구(evidence)를 달고 있고,
 * 그 문구가 어디서 나왔는지(source)는 모델 말이 아니라 {@link DebateCardGenerator} 가 찾아 적는다.
 *
 * @param bookType novel | manga | nonfiction
 */
public record DebateCard(String bookType, List<Claim> themes, List<Axis> axes, List<Misreading> misreadings,
                         List<Anchor> anchors, int version) {

    /** 생성 프롬프트·검사 규칙이 바뀌면 올린다. 저장된 카드의 버전이 다르면 다시 만든다 (버전 없는 옛 카드는 0) */
    public static final int VERSION = 2;

    public static final String PLOT = "줄거리";

    /** 스포일러 등급. 모르는 값은 ENDING 으로 본다 */
    public enum Spoiler { NONE, MID, ENDING }

    public record Claim(String text, String evidence, String source) {
    }

    public record Axis(String question, Spoiler spoiler, Claim pro, Claim con) {
    }

    public record Misreading(String misreading, Spoiler spoiler, Claim correction) {
    }

    /** @param kind scene | concept | thesis (저자 주장). spoiler 는 초반(NONE) / 중반(MID) / 결말(ENDING) */
    public record Anchor(String kind, Spoiler spoiler, Claim claim) {
    }

    public DebateCard {
        themes = themes == null ? List.of() : List.copyOf(themes);
        axes = axes == null ? List.of() : List.copyOf(axes);
        misreadings = misreadings == null ? List.of() : List.copyOf(misreadings);
        anchors = anchors == null ? List.of() : List.copyOf(anchors);
    }

    public DebateCard(String bookType, List<Claim> themes, List<Axis> axes, List<Misreading> misreadings,
                      List<Anchor> anchors) {
        this(bookType, themes, axes, misreadings, anchors, VERSION);
    }

    /** 켜진 기능의 항목만 남긴다. 토론 축(주제·축·오해)과 앵커·개념은 따로 켠다 */
    public DebateCard only(boolean debate, boolean anchor) {
        return new DebateCard(bookType, debate ? themes : List.of(), debate ? axes : List.of(),
                debate ? misreadings : List.of(), anchor ? anchors : List.of(), version);
    }

    /**
     * 채팅용: 상대가 다 읽었다는 보장이 없어서 주제·축·오해는 스포일러 등급이 있거나 줄거리 섹션에서 나오면 뺀다
     * (등급은 모델이 매긴 값이라 출처 조건을 한 번 더 건다). 앵커는 결말 등급만 뺀다 — 중반은 프롬프트에서 표시를 단다.
     */
    public DebateCard spoilerFree() {
        return new DebateCard(bookType,
                themes.stream().filter(DebateCard::safe).toList(),
                axes.stream().filter(a -> a.spoiler() == Spoiler.NONE && safe(a.pro()) && safe(a.con())).toList(),
                misreadings.stream().filter(m -> m.spoiler() == Spoiler.NONE && safe(m.correction())).toList(),
                anchors.stream().filter(a -> a.spoiler() != Spoiler.ENDING).toList(), version);
    }

    private static boolean safe(Claim c) {
        return !PLOT.equals(c.source());
    }
}

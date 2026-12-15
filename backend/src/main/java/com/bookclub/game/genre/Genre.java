package com.bookclub.game.genre;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 게임 안의 장르 그룹. 히로인 1명이 장르 1개를 담당.
 * 알라딘 카테고리 경로는 {@link GenreCategoryMapping} 으로 여기에 묶임.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Genre {

    /** 예: LITERATURE, MYSTERY */
    @Id
    @Column(length = 30)
    private String code;

    @Column(nullable = false, length = 30)
    private String name;

    /** 잠긴 히로인 실루엣 옆에 보여줄 힌트 */
    @Column(nullable = false, length = 100)
    private String hint;

    /** 추천 카드 만들 때 알라딘 검색어로 씀 */
    @Column(nullable = false, length = 30)
    private String searchKeyword;

    /** 점수 막대 색 (#hex) */
    @Column(nullable = false, length = 7)
    private String color;

    private int sortOrder;

    public Genre(String code, String name, String hint, String searchKeyword, String color, int sortOrder) {
        this.code = code;
        this.name = name;
        this.hint = hint;
        this.searchKeyword = searchKeyword;
        this.color = color;
        this.sortOrder = sortOrder;
    }
}

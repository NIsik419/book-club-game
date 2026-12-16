package com.bookclub.game.recommend;

import java.util.regex.Pattern;

/**
 * 성인 도서 거르기. 카카오·정보나루 응답에는 성인 표시 필드가 없어서(NOTES-claude2.md 참고)
 * 제목과 소개글에 적힌 표시 문구로만 판단한다. "성인 ADHD", "에로스" 같은 일반 책은 걸리지 않게 좁게 잡는다.
 */
final class AdultBookFilter {

    private static final Pattern IN_TITLE = Pattern.compile(
            "19\\s*금|19\\s*세\\s*(미만|이상|이용가|관람가)|[\\[(]\\s*19\\s*\\+?\\s*[\\])]|청소년\\s*유해"
                    + "|성인\\s*(용|만화|소설|웹툰|로맨스)|에로\\s*(소설|만화|티카)|관능\\s*소설|야설");

    /** 소개글은 내용 설명에 나이가 흔히 나오므로 판매 제한 문구만 본다 */
    private static final Pattern IN_DESCRIPTION = Pattern.compile(
            "19\\s*금|19\\s*세\\s*미만\\s*(구독|이용|판매|열람)\\s*(불가|금지)|청소년\\s*(유해\\s*(매체|간행)|(구독|이용|열람)\\s*불가)");

    private AdultBookFilter() {
    }

    static boolean isAdult(String title, String description) {
        return title != null && IN_TITLE.matcher(title).find()
                || description != null && IN_DESCRIPTION.matcher(description).find();
    }
}

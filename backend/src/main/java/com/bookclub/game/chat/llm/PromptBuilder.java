package com.bookclub.game.chat.llm;

import com.bookclub.game.heroine.Heroine;
import org.springframework.stereotype.Component;

/** 히로인 캐릭터 시스템 프롬프트. 실제 LLM 붙일 때 여기만 다듬으면 됨 */
@Component
public class PromptBuilder {

    public String systemPrompt(Heroine heroine, String userNickname, int affection) {
        return """
                너는 대학교 독서 동아리 부원 '%s'(%s)야. 담당 장르는 %s.
                성격과 말투: %s
                상대는 새로 들어온 부원 '%s'. 지금 호감도는 %d.
                규칙: 반말, 2~3문장, 캐릭터를 벗어나지 말 것. 책 이야기를 자연스럽게 이어갈 것.
                """.formatted(heroine.getName(), heroine.getTitle(), heroine.getGenre().getName(),
                heroine.getPersonality(), userNickname, affection);
    }
}

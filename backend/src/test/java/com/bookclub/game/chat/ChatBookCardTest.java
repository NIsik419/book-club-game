package com.bookclub.game.chat;

import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.card.BookCardSource;
import com.bookclub.game.chat.ChatService.ChatBook;
import com.bookclub.game.chat.ChatService.PreparedChat;
import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.LlmRequest;
import com.bookclub.game.chat.llm.PromptBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 채팅 책 카드 주입: 책이 없거나 실패하면 현행 프롬프트 그대로, 있으면 뒤에만 붙는다 */
class ChatBookCardTest {

    final LlmClient llm = mock(LlmClient.class);
    final BookCardSource source = mock(BookCardSource.class);
    final PromptBuilder pb = new PromptBuilder();
    final ChatService service = spy(new ChatService(null, null, pb, null, null, llm, source,
            mock(com.bookclub.game.book.debate.DebateCardService.class), null, null));

    PreparedChat prepared(boolean recommend) {
        return new PreparedChat(1L, "seoha", new LlmRequest("SYSTEM", List.of(), "안녕"), recommend, null);
    }

    @Test
    void 책이_없으면_프롬프트가_그대로다() {
        when(llm.usesBookCard()).thenReturn(true);
        doReturn(null).when(service).pickChatBook(1L, "seoha");
        PreparedChat p = prepared(false);
        assertThat(service.withBookCard(p)).isSameAs(p);
        verifyNoInteractions(source);
    }

    @Test
    void 카드를_안_쓰는_LLM이면_위키를_조회하지_않는다() {
        when(llm.usesBookCard()).thenReturn(false);
        PreparedChat p = prepared(false);
        assertThat(service.withBookCard(p)).isSameAs(p);
        verifyNoInteractions(source);
        verify(service, never()).pickChatBook(any(), any());
    }

    @Test
    void 추천_턴에는_책카드를_붙이지_않는다() {
        when(llm.usesBookCard()).thenReturn(true);
        PreparedChat p = prepared(true);
        assertThat(service.withBookCard(p)).isSameAs(p);
        verify(service, never()).pickChatBook(any(), any());
    }

    @Test
    void 책이_있으면_시스템프롬프트_뒤에_카드가_붙고_나머지는_같다() {
        when(llm.usesBookCard()).thenReturn(true);
        doReturn(new ChatBook("어린 왕자", "생텍쥐페리", null)).when(service).pickChatBook(1L, "seoha");
        when(source.find("어린 왕자", "생텍쥐페리")).thenReturn(Optional.of(
                new BookCard("위키백과", "어린 왕자", "u", "개요.", "결말 줄거리", "여우")));
        PreparedChat out = service.withBookCard(prepared(false));
        assertThat(out.llmRequest().systemPrompt()).startsWith("SYSTEM").contains("confidence: high").doesNotContain("결말 줄거리");
        assertThat(out.llmRequest().userMessage()).isEqualTo("안녕");
    }

    @Test
    void 위키에서_못_찾으면_low_카드로_아는_척을_막는다() {
        when(llm.usesBookCard()).thenReturn(true);
        doReturn(new ChatBook("안개도서관의 필경사", "박하진", null)).when(service).pickChatBook(1L, "seoha");
        when(source.find(any(), any())).thenReturn(Optional.empty());
        assertThat(service.withBookCard(prepared(false)).llmRequest().systemPrompt()).contains("confidence: low");
    }

    @Test
    void 조회가_터져도_채팅은_현행대로_나간다() {
        when(llm.usesBookCard()).thenReturn(true);
        doReturn(new ChatBook("t", "a", null)).when(service).pickChatBook(1L, "seoha");
        when(source.find(any(), any())).thenThrow(new IllegalStateException("boom"));
        PreparedChat p = prepared(false);
        assertThat(service.withBookCard(p)).isSameAs(p);
    }
}

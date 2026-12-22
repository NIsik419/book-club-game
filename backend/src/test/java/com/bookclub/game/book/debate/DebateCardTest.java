package com.bookclub.game.book.debate;

import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.card.BookCardSource;
import com.bookclub.game.chat.llm.LlmClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DebateCardTest {

    private final ObjectMapper om = new ObjectMapper();
    private final Map<String, String> materials = DebateCardGenerator.materials(
            new BookCard("위키백과", "t", "u", "사막에 불시착한 조종사가 어린 왕자를 만난다.",
                    "여우는 길들인다는 것이 관계를 맺는 것이라고 말한다. 어린 왕자는 마지막에 뱀에게 물린다.", ""),
            "어른들을 위한 동화라고 불리는 책이다.");

    private static final String JSON = """
            {"bookType":"novel","themes":[{"text":"관계","evidence":"관계를 맺는 것이라고 말한다"}],
             "axes":[
              {"question":"길들임은 책임인가","spoiler":"NONE",
               "pro":{"text":"책임이다","evidence":"사막에 불시착한 조종사가"},"con":{"text":"아니다","evidence":"어른들을 위한 동화라고"}},
              {"question":"근거가 한쪽뿐","spoiler":"NONE",
               "pro":{"text":"a","evidence":"사막에 불시착한 조종사가"},"con":{"text":"b","evidence":"자료에 없는 지어낸 문장입니다"}},
              {"question":"줄거리 근거","spoiler":"NONE",
               "pro":{"text":"a","evidence":"마지막에 뱀에게 물린다"},"con":{"text":"b","evidence":"어른들을 위한 동화라고"}}],
             "misreadings":[],
             "anchors":[{"kind":"ending","spoiler":"NONE","claim":{"text":"결말","evidence":"마지막에 뱀에게 물린다"}}]}
            """;

    @Test
    void 근거가_자료에_없는_축은_버리고_출처는_서버가_적는다() throws Exception {
        DebateCard card = DebateCardGenerator.parse(om.readTree(JSON), materials);

        assertThat(card.axes()).extracting(DebateCard.Axis::question).containsExactly("길들임은 책임인가", "줄거리 근거");
        assertThat(card.axes().get(0).pro().source()).isEqualTo("개요");
        assertThat(card.axes().get(0).con().source()).isEqualTo("서점 소개글");
        assertThat(card.anchors().get(0).spoiler()).isEqualTo(DebateCard.Spoiler.ENDING);
    }

    @Test
    void 채팅용은_줄거리에서_나온_항목과_결말을_뺀다() throws Exception {
        DebateCard chat = DebateCardGenerator.parse(om.readTree(JSON), materials).spoilerFree();

        assertThat(chat.axes()).extracting(DebateCard.Axis::question).containsExactly("길들임은 책임인가");
        assertThat(chat.themes()).isEmpty();
        assertThat(chat.anchors()).isEmpty();
    }

    @Test
    void 자료_조회가_실패하면_만들지도_저장하지도_않는다() {
        BookDebateCardRepository repo = mock(BookDebateCardRepository.class);
        BookCardSource source = mock(BookCardSource.class);
        LlmClient llm = mock(LlmClient.class);
        when(source.findForDebate(any(), any())).thenThrow(new java.io.UncheckedIOException(new java.io.IOException("429")));

        assertThat(new DebateCardService(repo, source, llm, om, true).getOrCreate("9790000000000", "t", "a", "소개글"))
                .isEmpty();
        verify(repo, never()).save(any());
        verifyNoInteractions(llm);
    }

    @Test
    void ISBN당_한_번만_만들고_꺼져_있으면_부르지_않는다() {
        BookDebateCardRepository repo = mock(BookDebateCardRepository.class);
        BookCardSource source = mock(BookCardSource.class);
        LlmClient llm = mock(LlmClient.class);
        when(source.findForDebate(any(), any())).thenReturn(Optional.empty());

        assertThat(new DebateCardService(repo, source, llm, om, false).getOrCreate("9790000000000", "t", "a", "소개글"))
                .isEmpty();
        verifyNoInteractions(repo, source, llm);

        DebateCardService on = new DebateCardService(repo, source, llm, om, true);
        when(llm.generateJson(any(), any())).thenReturn(Optional.of(JSON));
        BookDebateCardEntry[] saved = new BookDebateCardEntry[1];
        when(repo.save(any())).thenAnswer(i -> saved[0] = i.getArgument(0));
        when(repo.findById("9790000000000")).thenAnswer(i -> Optional.ofNullable(saved[0]));

        on.getOrCreate("9790000000000", "t", "a", "어른들을 위한 동화라고 불리는 책이다.");
        assertThat(on.getOrCreate("9790000000000", "t", "a", "어른들을 위한 동화라고 불리는 책이다.")).isPresent();
        verify(llm, times(1)).generateJson(any(), any());
    }
}

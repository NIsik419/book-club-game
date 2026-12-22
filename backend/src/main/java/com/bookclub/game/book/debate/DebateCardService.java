package com.bookclub.game.book.debate;

import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.card.BookCardSource;
import com.bookclub.game.chat.llm.LlmClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/**
 * ISBN 별 카드(앵커·개념, 토론 축) 조회·생성. {@code book-anchor.enabled}·{@code book-debate.enabled} 가 둘 다
 * 꺼져 있으면(기본) 아무것도 하지 않는다. 돌려주는 카드에는 켜진 기능의 항목만 담긴다. 어떤 실패도 empty 로 넘긴다.
 */
@Slf4j
@Service
public class DebateCardService {

    private final BookDebateCardRepository repository;
    private final BookCardSource bookCardSource;
    private final LlmClient llmClient;
    private final ObjectMapper om;
    private final boolean debate;
    private final boolean anchor;

    public DebateCardService(BookDebateCardRepository repository, BookCardSource bookCardSource, LlmClient llmClient,
                             ObjectMapper om, @Value("${book-debate.enabled:false}") boolean debate,
                             @Value("${book-anchor.enabled:false}") boolean anchor) {
        this.repository = repository;
        this.bookCardSource = bookCardSource;
        this.llmClient = llmClient;
        this.om = om;
        this.debate = debate;
        this.anchor = anchor;
    }

    /** 만들어 둔 것만 본다 (채팅: 첫 글자가 늦어지지 않게 생성하지 않음) */
    public Optional<DebateCard> cached(String isbn13) {
        return load(isbn13).map(c -> c.only(debate, anchor));
    }

    /** 저장된 카드. 버전이 다르면 없는 것으로 봐서 다음 독후감 때 다시 만든다 */
    private Optional<DebateCard> load(String isbn13) {
        if (!(debate || anchor) || isbn13 == null) return Optional.empty();
        try {
            Optional<BookDebateCardEntry> hit = repository.findById(isbn13);
            if (hit.isEmpty()) return Optional.empty();
            DebateCard card = om.readValue(hit.get().getJson(), DebateCard.class);
            return card.version() == DebateCard.VERSION ? Optional.of(card) : Optional.empty();
        } catch (IOException | RuntimeException e) {
            log.warn("토론거리 읽기 실패 ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** 있으면 그대로, 없으면 한 번 만들어 저장 (독후감 답장) */
    public Optional<DebateCard> getOrCreate(String isbn13, String title, String author, String description) {
        if (!(debate || anchor) || isbn13 == null) return Optional.empty();
        Optional<DebateCard> hit = cached(isbn13);
        if (hit.isPresent()) return hit;
        try {
            BookCard source = bookCardSource.findForDebate(title, author).orElse(null);
            Map<String, String> materials = DebateCardGenerator.materials(source, description);
            if (materials.isEmpty()) return Optional.empty();
            Optional<String> raw = llmClient.generateJson(DebateCardGenerator.prompt(title, author, materials),
                    DebateCardGenerator.schema(om));
            if (raw.isEmpty()) return Optional.empty();
            DebateCard card = DebateCardGenerator.parse(om.readTree(raw.get()), materials,
                    reason -> log.info("앵커 버림 (isbn {}): {}", isbn13, reason));
            repository.save(new BookDebateCardEntry(isbn13, om.writeValueAsString(card)));
            return Optional.of(card.only(debate, anchor));
        } catch (IOException | RuntimeException e) {
            log.warn("토론거리 생성 실패 ({}): 없이 진행", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}

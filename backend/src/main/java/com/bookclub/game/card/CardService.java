package com.bookclub.game.card;

import com.bookclub.game.affection.AffectionStage;
import com.bookclub.game.card.CardDtos.CardView;
import com.bookclub.game.card.CardDtos.CollectionResponse;
import com.bookclub.game.card.CardDtos.HeroineCards;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 카드 지급과 도감. 지급은 "지금 호감도 단계까지의 카드 중 없는 것"을 채우는 방식이라
 * 여러 번 불러도 같은 카드를 두 번 주지 않고, 예전에 쌓인 호감도도 나중에 카드로 바뀐다.
 */
@Service
@RequiredArgsConstructor
public class CardService {

    private final CardCatalog catalog;
    private final UserCardRepository userCardRepository;
    private final UserHeroineRepository userHeroineRepository;

    /** 호감도가 바뀐 뒤 부름. 새로 받은 카드만 돌려줌 (낮은 단계부터) */
    @Transactional
    public List<CardDefinition> grantUpTo(Long userId, String heroineCode, int affection) {
        Set<String> owned = userCardRepository.findAllByUserIdAndHeroineCode(userId, heroineCode).stream()
                .map(UserCard::getCardCode).collect(Collectors.toSet());
        return grant(userId, heroineCode, affection, owned);
    }

    private List<CardDefinition> grant(Long userId, String heroineCode, int affection, Set<String> owned) {
        int stage = AffectionStage.of(affection).number();
        List<CardDefinition> granted = new ArrayList<>();
        for (CardDefinition card : catalog.upTo(heroineCode, stage)) {
            if (!owned.contains(card.code())) {
                userCardRepository.save(new UserCard(userId, card));
                granted.add(card);
            }
        }
        return granted;
    }

    @Transactional
    public CollectionResponse collection(Long userId) {
        List<UserHeroine> heroines = syncAll(userId);
        Map<String, UserCard> owned = ownedByCode(userId);

        List<HeroineCards> groups = heroines.stream()
                .sorted(Comparator.comparingInt(uh -> uh.getHeroine().getSortOrder()))
                .map(uh -> {
                    Heroine h = uh.getHeroine();
                    AffectionStage stage = AffectionStage.of(uh.getAffection());
                    AffectionStage next = stage.next();
                    List<CardView> cards = catalog.upTo(h.getCode(), 5).stream()
                            .map(c -> view(c, uh, owned.get(c.code()))).toList();
                    return new HeroineCards(h.getCode(), uh.isUnlocked() ? h.getName() : null, h.getGenre().getCode(),
                            uh.isUnlocked(), uh.getAffection(), stage.number(), stage.label(),
                            next == null ? null : next.threshold(), cards);
                }).toList();
        int total = groups.stream().mapToInt(g -> g.cards().size()).sum();
        return new CollectionResponse(owned.size(), total, groups);
    }

    /** 아직 획득 연출을 안 본 카드. 로비 등에 들어올 때 불러서 차례로 보여 줌 */
    @Transactional
    public List<CardView> pending(Long userId) {
        Map<String, UserHeroine> heroines = syncAll(userId).stream()
                .collect(Collectors.toMap(uh -> uh.getHeroine().getCode(), Function.identity()));
        return userCardRepository.findAllByUserIdAndSeenFalseOrderByObtainedAtAscIdAsc(userId).stream()
                .map(uc -> catalog.find(uc.getCardCode())
                        .map(c -> view(c, heroines.get(c.heroineCode()), uc)).orElse(null))
                .filter(v -> v != null)
                .sorted(Comparator.comparing(CardView::obtainedAt).thenComparingInt(CardView::stage))
                .toList();
    }

    @Transactional
    public void markSeen(Long userId, String cardCode) {
        UserCard card = userCardRepository.findByUserIdAndCardCode(userId, cardCode)
                .orElseThrow(() -> ApiException.notFound("CARD_NOT_OWNED", "아직 없는 카드예요."));
        card.markSeen();
    }

    /** 방금 받은 카드 응답 (독후감 선택 결과 등) */
    @Transactional(readOnly = true)
    public CardView ownedView(CardDefinition c, UserHeroine uh) {
        return view(c, uh, userCardRepository.findByUserIdAndCardCode(uh.getUser().getId(), c.code()).orElse(null));
    }

    /** 카드 한 장을 응답 모양으로. 히로인 상태(uh)가 없으면 잠긴 것처럼 */
    public CardView view(CardDefinition c, UserHeroine uh, UserCard owned) {
        AffectionStage stage = AffectionStage.byNumber(c.stage());
        boolean unlocked = uh != null && uh.isUnlocked();
        boolean has = owned != null;
        return new CardView(c.code(), c.heroineCode(),
                unlocked ? uh.getHeroine().getName() : null,
                uh == null ? null : uh.getHeroine().getGenre().getCode(),
                c.stage(), stage.label(), stage.threshold(), c.rarity(), stage.unlocks(),
                has, has && !owned.isSeen(), has ? owned.getObtainedAt() : null,
                has ? c.title() : null, has ? c.quote() : null, has ? c.art() : null);
    }

    private List<UserHeroine> syncAll(Long userId) {
        List<UserHeroine> heroines = userHeroineRepository.findAllByUserId(userId);
        Set<String> owned = ownedByCode(userId).keySet(); // 부원·단계마다 exists 를 부르지 않게 한 번에
        for (UserHeroine uh : heroines) {
            if (uh.isUnlocked()) grant(userId, uh.getHeroine().getCode(), uh.getAffection(), owned);
        }
        return heroines;
    }

    private Map<String, UserCard> ownedByCode(Long userId) {
        return userCardRepository.findAllByUserIdOrderByObtainedAtAscIdAsc(userId).stream()
                .collect(Collectors.toMap(UserCard::getCardCode, Function.identity(), (a, b) -> a));
    }
}

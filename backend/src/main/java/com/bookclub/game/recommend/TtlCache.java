package com.bookclub.game.recommend;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 아주 작은 메모리 캐시. 정보나루 목록(장르 풀·인기·마니아 추천)과 카카오 ISBN 조회를 하루쯤 들고 있어서
 * 추천 화면을 열 때마다 외부 API 를 수십 번 부르지 않게 한다. 실패(예외)는 캐시하지 않는다.
 * 정보나루 이미지 URL 은 애초에 LibraryBook 에 없으므로 여기에도 안 들어온다.
 */
final class TtlCache<K, V> {

    private record Entry<V>(V value, long expiresAt) {
    }

    private final Map<K, Entry<V>> map = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final Clock clock;
    private final int maxSize;

    TtlCache(Duration ttl, int maxSize) {
        this(ttl, maxSize, Clock.systemUTC());
    }

    TtlCache(Duration ttl, int maxSize, Clock clock) {
        this.ttl = ttl;
        this.maxSize = maxSize;
        this.clock = clock;
    }

    V get(K key, Supplier<V> loader) {
        long now = clock.millis();
        Entry<V> e = map.get(key);
        if (e != null && e.expiresAt() > now) return e.value();
        V value = loader.get();
        if (map.size() >= maxSize) {
            map.entrySet().removeIf(x -> x.getValue().expiresAt() <= now);
            if (map.size() >= maxSize) map.clear();
        }
        map.put(key, new Entry<>(value, now + ttl.toMillis()));
        return value;
    }

    void clear() {
        map.clear();
    }
}

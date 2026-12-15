package com.bookclub.game.book.aladin;

import java.util.List;
import java.util.Optional;

/**
 * 알라딘 Open API 추상화.
 * aladin.mode=stub (기본) → {@link StubAladinClient}, aladin.mode=http → {@link HttpAladinClient}
 */
public interface AladinClient {

    List<AladinBook> search(String query);

    Optional<AladinBook> lookup(String isbn13);
}

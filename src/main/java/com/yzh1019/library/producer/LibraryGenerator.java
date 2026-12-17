package com.yzh1019.library.producer;

import java.util.Random;

public class LibraryGenerator {
    private static final int[] RATINGS = {100, 50, 0};
    private final Random random;

    public LibraryGenerator(long seed) {
        random = new Random(seed);
    }

    public LibraryRecord next() {
        var book = BookCatalog.BOOKS.get(random.nextInt(BookCatalog.BOOKS.size()));
        return new LibraryRecord(1 + random.nextInt(2000), book.id(), book.name(), book.stockQty(),
                book.category(), RATINGS[random.nextInt(RATINGS.length)], random.nextBoolean() ? "A" : "B");
    }
}

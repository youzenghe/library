package com.yzh1019.library.statistics;

import java.util.List;

public final class LibraryModels {
    private LibraryModels() {}

    public record Meta(boolean ready, long batchNumber, String statTime) {}
    public record Book(String bookId, String bookName, String category, int stockQty,
                       long totalCount, long stockCount, long borrowedCount, String statTime) {}
    public record Category(String name, long count) {}
    public record Overview(long stock, long borrowed, long total, long bookCount,
                           double borrowRate, Double previousBorrowRate, Double borrowRateDelta,
                           String borrowRateFormula, Meta meta) {}
    public record Ranking(List<Book> items, double averageBorrowed, Meta meta) {}
    public record Categories(List<Category> items, long total, long categoryCount,
                             long otherCategoryCount, long otherCount, Meta meta) {}
    public record Books(List<Book> items, long total, int page, int size, Meta meta) {}
}

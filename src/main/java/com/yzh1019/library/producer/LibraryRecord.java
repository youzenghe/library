package com.yzh1019.library.producer;

public record LibraryRecord(int userId, String bookId, String bookName, int stockQty,
                            String category, int rating, String status) {
    public String toTsv() {
        return String.join("\t", Integer.toString(userId), bookId, bookName,
                Integer.toString(stockQty), category, Integer.toString(rating), status);
    }

    public boolean valid() {
        return userId >= 1 && userId <= 2000 && stockQty >= 0
                && (rating == 0 || rating == 50 || rating == 100)
                && ("A".equals(status) || "B".equals(status))
                && clean(bookId) && clean(bookName) && clean(category);
    }

    private static boolean clean(String value) {
        return value != null && !value.isBlank() && !value.contains("\t")
                && !value.contains("\n") && !value.contains("\r");
    }
}

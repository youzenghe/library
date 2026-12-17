package com.yzh1019.library.statistics;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.yzh1019.library.statistics.LibraryModels.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class LibraryService {
    private static final String BORROW_RATE_FORMULA = "出借率 = 出借记录数 ÷ 总记录数 × 100%";
    private static final int TOP_CATEGORIES = 5;
    private final LibraryRepository repository;

    public LibraryService(LibraryRepository repository) {
        this.repository = repository;
    }

    public Meta meta() {
        return repository.meta();
    }

    public Overview overview() {
        Meta meta = repository.meta();
        if (!meta.ready()) {
            return new Overview(0, 0, 0, 0, 0.0, null, null, BORROW_RATE_FORMULA, meta);
        }
        Map<String, Double> values = repository.values("overview", meta.statTime());
        double borrowRate = round(values.getOrDefault("borrow_rate", 0.0));
        Double previousBorrowRate = repository.previousBorrowRate(meta.statTime());
        if (previousBorrowRate != null) previousBorrowRate = round(previousBorrowRate);
        Double borrowRateDelta = previousBorrowRate == null ? null : round(borrowRate - previousBorrowRate);
        return new Overview(count(values.get("stock")), count(values.get("borrowed")),
                count(values.get("total")), count(values.get("book_count")), borrowRate,
                previousBorrowRate, borrowRateDelta, BORROW_RATE_FORMULA, meta);
    }

    public Ranking ranking(int limit) {
        Meta meta = repository.meta();
        List<Book> books = loadBooks(meta);
        double averageBorrowed = round(books.stream().mapToLong(Book::borrowedCount).average().orElse(0.0));
        List<Book> top = books.stream()
                .filter(book -> book.borrowedCount() > 0)
                .sorted(Comparator.comparingLong(Book::borrowedCount).reversed().thenComparing(Book::bookId))
                .limit(limit)
                .toList();
        return new Ranking(top, averageBorrowed, meta);
    }

    public Categories categories() {
        Meta meta = repository.meta();
        Map<String, Double> values = meta.ready()
                ? repository.values("category", meta.statTime()) : Map.of();
        List<Category> all = values.entrySet().stream()
                .map(entry -> new Category(entry.getKey(), count(entry.getValue())))
                .sorted(Comparator.comparingLong(Category::count).reversed().thenComparing(Category::name))
                .toList();
        long total = all.stream().mapToLong(Category::count).sum();
        List<Category> top = all.stream().limit(TOP_CATEGORIES).toList();
        long otherCategoryCount = Math.max(0L, all.size() - top.size());
        long other = total - top.stream().mapToLong(Category::count).sum();
        return new Categories(top, total, all.size(), otherCategoryCount, other, meta);
    }

    public Books search(String query, int page, int size) {
        Meta meta = repository.meta();
        List<Book> all = loadBooks(meta);
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        List<Book> matched = all.stream()
                .filter(book -> needle.isEmpty()
                        || book.bookId().toLowerCase(Locale.ROOT).contains(needle)
                        || book.bookName().toLowerCase(Locale.ROOT).contains(needle)
                        || book.category().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        int from = (int) Math.min((long) page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        return new Books(matched.subList(from, to), matched.size(), page, size, meta);
    }

    private List<Book> loadBooks(Meta meta) {
        if (!meta.ready()) return List.of();
        Map<String, Double> info = repository.values("book_info", meta.statTime());
        Map<String, Double> status = repository.values("book_status", meta.statTime());
        Map<String, Double> totals = repository.values("book_total", meta.statTime());

        Map<String, long[]> statusByBook = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : status.entrySet()) {
            String key = entry.getKey();
            if (key.endsWith("_stock")) {
                statusByBook.computeIfAbsent(key.substring(0, key.length() - 6), ignored -> new long[2])[0]
                        = count(entry.getValue());
            } else if (key.endsWith("_borrowed")) {
                statusByBook.computeIfAbsent(key.substring(0, key.length() - 9), ignored -> new long[2])[1]
                        = count(entry.getValue());
            }
        }

        List<Book> books = new ArrayList<>();
        for (Map.Entry<String, Double> entry : info.entrySet()) {
            String[] parts = entry.getKey().split("\\|", 3);
            if (parts.length != 3) continue;
            String bookId = parts[0];
            long[] counts = statusByBook.getOrDefault(bookId, new long[2]);
            long totalCount = count(totals.get(bookId));
            if (totalCount == 0) totalCount = counts[0] + counts[1];
            books.add(new Book(bookId, parts[1], parts[2], countToInt(entry.getValue()),
                    totalCount, counts[0], counts[1], meta.statTime()));
        }
        books.sort(Comparator.comparing(Book::bookId));
        return books;
    }

    private static long count(Double value) {
        return value == null ? 0L : Math.round(value);
    }

    private static int countToInt(Double value) {
        return value == null ? 0 : (int) Math.round(value);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

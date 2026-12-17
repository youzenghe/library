package com.yzh1019.library.producer;

import java.util.List;

public final class BookCatalog {
    private BookCatalog() {}

    public record Entry(String id, String name, String category, int stockQty) {}

    public static final List<Entry> BOOKS = List.of(
            new Entry("B0001", "活着", "文学", 12),
            new Entry("B0002", "平凡的世界", "文学", 16),
            new Entry("B0003", "百年孤独", "文学", 8),
            new Entry("B0004", "小王子", "文学", 20),
            new Entry("B0005", "三体", "科幻", 15),
            new Entry("B0006", "流浪地球", "科幻", 10),
            new Entry("B0007", "银河帝国", "科幻", 7),
            new Entry("B0008", "时间简史", "科学", 11),
            new Entry("B0009", "万物简史", "科学", 13),
            new Entry("B0010", "物种起源", "科学", 9),
            new Entry("B0011", "中国通史", "历史", 18),
            new Entry("B0012", "全球通史", "历史", 14),
            new Entry("B0013", "明朝那些事儿", "历史", 22),
            new Entry("B0014", "Java 核心技术", "计算机", 17),
            new Entry("B0015", "深入理解 Java 虚拟机", "计算机", 10),
            new Entry("B0016", "算法图解", "计算机", 19),
            new Entry("B0017", "数据库系统概念", "计算机", 12),
            new Entry("B0018", "经济学原理", "经济", 15),
            new Entry("B0019", "国富论", "经济", 6),
            new Entry("B0020", "思考，快与慢", "心理", 14));
}

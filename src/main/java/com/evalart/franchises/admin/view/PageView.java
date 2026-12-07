package com.evalart.franchises.admin.view;

import java.util.List;

public record PageView<T>(List<T> items, int page, int size, long total) {

    public static <T> PageView<T> slice(List<T> all, PageParams params) {
        int from = (int) Math.min(params.offset(), all.size());
        int to = Math.min(from + params.size(), all.size());
        return new PageView<>(all.subList(from, to), params.page(), params.size(), all.size());
    }

    public int totalPages() {
        return (int) Math.max(1, (total + size - 1) / size);
    }

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages();
    }
}

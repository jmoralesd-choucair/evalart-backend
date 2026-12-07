package com.evalart.franchises.admin.view;

public record PageParams(int page, int size) {

    public static final int DEFAULT_SIZE = 25;
    private static final int MAX_SIZE = 100;

    public static PageParams of(Integer page, Integer size) {
        int safeSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        int safePage = page == null || page < 0 ? 0 : page;
        return new PageParams(safePage, safeSize);
    }

    public long offset() {
        return (long) page * size;
    }
}

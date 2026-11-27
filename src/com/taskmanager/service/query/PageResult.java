package com.taskmanager.service.query;

import java.util.List;

/** One page of results plus the numbers a client needs to show pagination. */
public final class PageResult<T> {

    private final List<T> items;
    private final int page;
    private final int size;
    private final int totalItems;
    private final int totalPages;

    public PageResult(List<T> items, int page, int size, int totalItems) {
        this.items = List.copyOf(items);
        this.page = page;
        this.size = size;
        this.totalItems = totalItems;
        this.totalPages = (totalItems + size - 1) / size;
    }

    public List<T> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public int getTotalItems() { return totalItems; }
    public int getTotalPages() { return totalPages; }
}

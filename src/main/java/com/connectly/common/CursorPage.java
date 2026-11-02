package com.connectly.common;

import java.util.List;

/**
 * Pagination for feeds that grow while being read (chats). {@code content} is newest first;
 * pass {@code nextBefore} as the {@code before} parameter to get the next, older page.
 * Unlike page numbers this never repeats or skips items when new ones arrive.
 */
public record CursorPage<T>(List<T> content, boolean hasMore, Long nextBefore) {
}

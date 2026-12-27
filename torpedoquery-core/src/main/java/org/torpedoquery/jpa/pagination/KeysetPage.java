/**
 * Copyright (C) 2011 Xavier Jodoin (xavier@jodoin.me)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.torpedoquery.jpa.pagination;

import java.util.Collections;
import java.util.List;

/**
 * Result page returned by {@link KeysetPagination}, avoiding deep {@code OFFSET} scans.
 *
 * @param <T> element type
 */
public final class KeysetPage<T> {

    private final List<T> content;
    private final int pageSize;
    private final boolean hasNext;
    private final KeysetCursor nextCursor;
    private final KeysetCursor previousCursor;

    public KeysetPage(List<T> content, int pageSize, boolean hasNext, KeysetCursor nextCursor, KeysetCursor previousCursor) {
        this.content = Collections.unmodifiableList(content);
        this.pageSize = pageSize;
        this.hasNext = hasNext;
        this.nextCursor = nextCursor;
        this.previousCursor = previousCursor;
    }

    public List<T> getContent() {
        return content;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getSize() {
        return content.size();
    }

    public boolean isEmpty() {
        return content.isEmpty();
    }

    public boolean hasNext() {
        return hasNext;
    }

    public KeysetCursor getNextCursor() {
        return nextCursor;
    }

    public KeysetCursor getPreviousCursor() {
        return previousCursor;
    }
}

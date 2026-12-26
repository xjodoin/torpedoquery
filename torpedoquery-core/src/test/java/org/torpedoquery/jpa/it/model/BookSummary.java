package org.torpedoquery.jpa.it.model;

import java.util.Objects;

/**
 * Java record with compact constructor enforcing non-null invariants.
 * Verifies {@code selectNew(BookSummary.class, ...)} avoids dummy allocation.
 */
public record BookSummary(Long id, String title, String authorName) {
    public BookSummary {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(authorName, "authorName must not be null");
    }
}

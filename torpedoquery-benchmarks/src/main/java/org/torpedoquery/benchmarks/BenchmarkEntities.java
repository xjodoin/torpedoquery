package org.torpedoquery.benchmarks;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

public final class BenchmarkEntities {

    private BenchmarkEntities() {
    }

    public record BenchSummary(Long id, String title, String authorName) {
    }

    @Entity(name = "BenchAuthor")
    public static class BenchAuthor {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String name;
        private String country;

        protected BenchAuthor() {
        }

        public BenchAuthor(String name, String country) {
            this.name = name;
            this.country = country;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getCountry() {
            return country;
        }
    }

    @Entity(name = "BenchBook")
    public static class BenchBook {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String title;
        private Integer pages;
        private BigDecimal price;
        private LocalDate publishedDate;
        private boolean active;

        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "author_id")
        private BenchAuthor author;

        protected BenchBook() {
        }

        public BenchBook(String title, Integer pages, BigDecimal price,
                         LocalDate publishedDate, boolean active, BenchAuthor author) {
            this.title = title;
            this.pages = pages;
            this.price = price;
            this.publishedDate = publishedDate;
            this.active = active;
            this.author = author;
        }

        public Long getId() {
            return id;
        }

        public String getTitle() {
            return title;
        }

        public Integer getPages() {
            return pages;
        }

        public BigDecimal getPrice() {
            return price;
        }

        public LocalDate getPublishedDate() {
            return publishedDate;
        }

        public boolean isActive() {
            return active;
        }

        public BenchAuthor getAuthor() {
            return author;
        }
    }
}

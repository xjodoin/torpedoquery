package org.torpedoquery.benchmarks;

import static org.torpedoquery.jpa.Torpedo.*;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.torpedoquery.benchmarks.BenchmarkEntities.BenchAuthor;
import org.torpedoquery.benchmarks.BenchmarkEntities.BenchBook;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.internal.TorpedoMagic;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;

/**
 * Compares query-building latency and allocations across TorpedoQuery (Static DSL),
 * TorpedoQuery (scoped {@link Torpedo#query}), JPA Criteria API, and raw JPQL strings.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Benchmark)
public class QueryBuildingBenchmark {

    private EntityManagerFactory emf;
    private CriteriaBuilder cb;

    @Setup
    public void setup() {
        PersistenceConfiguration config = new PersistenceConfiguration("bench-build")
                .managedClass(BenchAuthor.class)
                .managedClass(BenchBook.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:bench_build;DB_CLOSE_DELAY=-1")
                .property(PersistenceConfiguration.JDBC_USER, "sa")
                .property(PersistenceConfiguration.JDBC_PASSWORD, "")
                .property("hibernate.hbm2ddl.auto", "create-drop");
        emf = Persistence.createEntityManagerFactory(config);
        cb = emf.getCriteriaBuilder();
    }

    @TearDown
    public void tearDown() {
        TorpedoMagic.clear();
        if (emf != null) {
            emf.close();
        }
    }

    // ---- Simple Query ----

    @Benchmark
    public String simple_torpedoStatic() {
        BenchBook b = from(BenchBook.class);
        where(b.getTitle()).eq("Java Persistence");
        Query<BenchBook> q = select(b);
        String ql = q.getQuery();
        TorpedoMagic.clear();
        return ql;
    }

    @Benchmark
    public String simple_torpedoSession() {
        Query<BenchBook> q = Torpedo.query(BenchBook.class, (s, b) -> {
            s.where(b.getTitle()).eq("Java Persistence");
            return s.select(b);
        });
        return q.getQuery();
    }

    @Benchmark
    public CriteriaQuery<BenchBook> simple_jpaCriteria() {
        CriteriaQuery<BenchBook> cq = cb.createQuery(BenchBook.class);
        Root<BenchBook> root = cq.from(BenchBook.class);
        cq.select(root).where(cb.equal(root.get("title"), "Java Persistence"));
        return cq;
    }

    @Benchmark
    public String simple_rawJpql() {
        return "select b from BenchBook b where b.title = :title";
    }

    // ---- Medium Query (Join + Filter + OrderBy) ----

    @Benchmark
    public String medium_torpedoStatic() {
        BenchBook b = from(BenchBook.class);
        BenchAuthor a = innerJoin(b.getAuthor());
        where(b.isActive()).eq(true).and(a.getCountry()).eq("Canada");
        orderBy(desc(b.getPages()));
        Query<BenchBook> q = select(b);
        String ql = q.getQuery();
        TorpedoMagic.clear();
        return ql;
    }

    @Benchmark
    public CriteriaQuery<BenchBook> medium_jpaCriteria() {
        CriteriaQuery<BenchBook> cq = cb.createQuery(BenchBook.class);
        Root<BenchBook> root = cq.from(BenchBook.class);
        Join<Object, Object> author = root.join("author");
        cq.select(root)
                .where(cb.and(cb.isTrue(root.get("active")), cb.equal(author.get("country"), "Canada")))
                .orderBy(cb.desc(root.get("pages")));
        return cq;
    }

    // ---- Complex Query (Join + GroupBy + Having + OrderBy) ----

    @Benchmark
    public String complex_torpedoStatic() {
        BenchBook b = from(BenchBook.class);
        BenchAuthor a = innerJoin(b.getAuthor());
        where(b.isActive()).eq(true);
        groupBy(a.getName()).having(count(b)).gte(1L);
        orderBy(desc(count(b)), asc(a.getName()));
        Query<Object[]> q = select(a.getName(), count(b));
        String ql = q.getQuery();
        TorpedoMagic.clear();
        return ql;
    }

    @Benchmark
    public CriteriaQuery<Object[]> complex_jpaCriteria() {
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<BenchBook> root = cq.from(BenchBook.class);
        Join<Object, Object> author = root.join("author");
        cq.multiselect(author.get("name"), cb.count(root))
                .where(cb.isTrue(root.get("active")))
                .groupBy(author.get("name"))
                .having(cb.ge(cb.count(root), 1L))
                .orderBy(cb.desc(cb.count(root)), cb.asc(author.get("name")));
        return cq;
    }
}

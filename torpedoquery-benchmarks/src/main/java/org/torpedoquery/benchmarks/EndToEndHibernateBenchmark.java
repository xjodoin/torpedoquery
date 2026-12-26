package org.torpedoquery.benchmarks;

import static org.torpedoquery.jpa.Torpedo.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import org.torpedoquery.jpa.internal.TorpedoMagic;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;

/**
 * End-to-end build + execute benchmarks against Hibernate ORM 7.4.18.Final +
 * in-memory H2 2.6.260.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark)
public class EndToEndHibernateBenchmark {

    private EntityManagerFactory emf;
    private EntityManager em;

    @Setup
    public void setup() {
        PersistenceConfiguration config = new PersistenceConfiguration("bench-e2e")
                .managedClass(BenchAuthor.class)
                .managedClass(BenchBook.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:bench_e2e;DB_CLOSE_DELAY=-1")
                .property(PersistenceConfiguration.JDBC_USER, "sa")
                .property(PersistenceConfiguration.JDBC_PASSWORD, "")
                .property("hibernate.hbm2ddl.auto", "create-drop")
                .property("hibernate.show_sql", "false");
        emf = Persistence.createEntityManagerFactory(config);

        EntityManager seed = emf.createEntityManager();
        seed.getTransaction().begin();
        for (int a = 0; a < 10; a++) {
            String country = (a % 2 == 0) ? "Canada" : "France";
            BenchAuthor author = new BenchAuthor("Author " + a, country);
            seed.persist(author);
            for (int b = 0; b < 20; b++) {
                seed.persist(new BenchBook(
                        "Book " + a + "-" + b,
                        150 + b * 10,
                        BigDecimal.valueOf(20 + b),
                        LocalDate.of(2024, 1, (b % 28) + 1),
                        b % 3 != 0,
                        author));
            }
        }
        seed.getTransaction().commit();
        seed.close();

        em = emf.createEntityManager();
    }

    @TearDown
    public void tearDown() {
        TorpedoMagic.clear();
        if (em != null && em.isOpen()) {
            em.close();
        }
        if (emf != null) {
            emf.close();
        }
    }

    @Benchmark
    public List<BenchBook> joinFilter_torpedoStatic() {
        BenchBook b = from(BenchBook.class);
        BenchAuthor a = innerJoin(b.getAuthor());
        where(b.isActive()).eq(true).and(a.getCountry()).eq("Canada");
        orderBy(desc(b.getPages()));
        return select(b).setMaxResults(20).list(em);
    }

    @Benchmark
    public List<BenchBook> joinFilter_torpedoSession() {
        return org.torpedoquery.jpa.Torpedo.query(BenchBook.class, (s, b) -> {
            BenchAuthor a = s.innerJoin(b.getAuthor());
            s.where(b.isActive()).eq(true).and(a.getCountry()).eq("Canada");
            s.orderBy(desc(b.getPages()));
            return s.select(b).setMaxResults(20);
        }).list(em);
    }

    @Benchmark
    public List<BenchBook> joinFilter_jpaCriteria() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<BenchBook> cq = cb.createQuery(BenchBook.class);
        Root<BenchBook> root = cq.from(BenchBook.class);
        Join<Object, Object> author = root.join("author");
        cq.select(root)
                .where(cb.and(cb.isTrue(root.get("active")), cb.equal(author.get("country"), "Canada")))
                .orderBy(cb.desc(root.get("pages")));
        return em.createQuery(cq).setMaxResults(20).getResultList();
    }

    @Benchmark
    public List<BenchBook> joinFilter_rawJpql() {
        return em.createQuery(
                        "select b from BenchBook b inner join b.author a where b.active = :active and a.country = :country order by b.pages desc",
                        BenchBook.class)
                .setParameter("active", true)
                .setParameter("country", "Canada")
                .setMaxResults(20)
                .getResultList();
    }
}

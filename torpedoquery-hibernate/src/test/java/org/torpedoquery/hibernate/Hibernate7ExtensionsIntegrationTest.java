package org.torpedoquery.hibernate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.torpedoquery.jpa.Torpedo.*;

import java.math.BigDecimal;
import java.util.List;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.StatelessSession;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.TorpedoMagic;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

class Hibernate7ExtensionsIntegrationTest {

    @Entity(name = "Sale")
    static class Sale {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id;
        String region;
        String product;
        BigDecimal amount;

        protected Sale() {
        }

        Sale(String region, String product, BigDecimal amount) {
            this.region = region;
            this.product = product;
            this.amount = amount;
        }

        public Long getId() {
            return id;
        }

        public String getRegion() {
            return region;
        }

        public String getProduct() {
            return product;
        }

        public BigDecimal getAmount() {
            return amount;
        }
    }

    @Entity(name = "Category")
    static class Category {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id;
        String name;
        @ManyToOne
        Category parent;

        protected Category() {
        }

        Category(String name, Category parent) {
            this.name = name;
            this.parent = parent;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public Category getParent() {
            return parent;
        }
    }

    private static SessionFactory sessionFactory;

    @BeforeAll
    static void init() {
        sessionFactory = new Configuration()
                .addAnnotatedClass(Sale.class)
                .addAnnotatedClass(Category.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:torpedo_hib_it;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.connection.username", "sa")
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory();

        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();
            session.persist(new Sale("NA", "Laptop Pro", new BigDecimal("1500.00")));
            session.persist(new Sale("NA", "Mouse", new BigDecimal("50.00")));
            session.persist(new Sale("NA", "Monitor", new BigDecimal("400.00")));
            session.persist(new Sale("EU", "Laptop Air", new BigDecimal("1200.00")));
            session.persist(new Sale("EU", "Keyboard", new BigDecimal("120.00")));

            Category root = new Category("Tech", null);
            Category phones = new Category("Phones", root);
            Category laptops = new Category("Laptops", root);
            Category gaming = new Category("Gaming Laptops", laptops);
            session.persist(root);
            session.persist(phones);
            session.persist(laptops);
            session.persist(gaming);
            session.getTransaction().commit();
        }
    }

    @AfterAll
    static void close() {
        TorpedoMagic.clear();
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    @Test
    void nativeIlikeAndStatelessSession() {
        try (StatelessSession stateless = sessionFactory.openStatelessSession()) {
            Sale s = from(Sale.class);
            HibernateTorpedo.ilike(s.getProduct()).any("LAPTOP");
            orderBy(asc(s.getProduct()));
            Query<Sale> query = select(s);
            assertTrue(query.getQuery().contains("ilike"));

            List<Sale> sales = HibernateTorpedo.list(query, stateless);
            assertEquals(2, sales.size());
            assertEquals("Laptop Air", sales.get(0).getProduct());
            assertEquals("Laptop Pro", sales.get(1).getProduct());
        }
    }

    @Test
    void windowFunctionsPartitionAndOrderBy() {
        try (Session session = sessionFactory.openSession()) {
            Sale s = from(Sale.class);
            WindowFunction<Long> rn = HibernateTorpedo.rowNumber()
                    .partitionBy(s.getRegion())
                    .orderBy(desc(s.getAmount()));
            WindowFunction<BigDecimal> runningTotal = HibernateTorpedo.over(sum(s.getAmount()))
                    .partitionBy(s.getRegion());
            orderBy(asc(s.getRegion()), desc(s.getAmount()));

            Query<Object[]> query = select(s.getRegion(), s.getProduct(), rn, runningTotal);
            List<Object[]> rows = HibernateTorpedo.list(query, session);
            assertEquals(5, rows.size());

            // EU: Laptop Air (rank 1, total 1320), Keyboard (rank 2, total 1320)
            assertEquals("EU", rows.get(0)[0]);
            assertEquals("Laptop Air", rows.get(0)[1]);
            assertEquals(1L, ((Number) rows.get(0)[2]).longValue());
            assertEquals(0, new BigDecimal("1320.00").compareTo((BigDecimal) rows.get(0)[3]));
        }
    }

    @Test
    void aggregateFilterWhereClause() {
        try (Session session = sessionFactory.openSession()) {
            Sale s = from(Sale.class);
            groupBy(s.getRegion());
            orderBy(asc(s.getRegion()));

            var highValuePredicate = condition(s.getAmount()).gte(new BigDecimal("500.00"));
            Query<Object[]> query = select(
                    s.getRegion(),
                    count(s),
                    HibernateTorpedo.filter(count(s), highValuePredicate)
            );
            List<Object[]> rows = HibernateTorpedo.list(query, session);
            assertEquals(2, rows.size());
            // EU: 2 total, 1 >= 500
            assertEquals("EU", rows.get(0)[0]);
            assertEquals(2L, rows.get(0)[1]);
            assertEquals(1L, rows.get(0)[2]);
            // NA: 3 total, 1 >= 500
            assertEquals("NA", rows.get(1)[0]);
            assertEquals(3L, rows.get(1)[1]);
            assertEquals(1L, rows.get(1)[2]);
        }
    }

    @Test
    void inlineAggregateFilterInsideSelect() {
        try (Session session = sessionFactory.openSession()) {
            Sale s = from(Sale.class);
            groupBy(s.getRegion());
            orderBy(asc(s.getRegion()));

            Query<Object[]> query = select(
                    s.getRegion(),
                    count(s),
                    HibernateTorpedo.filter(count(s), condition(s.getAmount()).gte(new BigDecimal("500.00")))
            );
            List<Object[]> rows = HibernateTorpedo.list(query, session);
            assertEquals(2, rows.size());
            assertEquals("EU", rows.get(0)[0]);
            assertEquals(1L, rows.get(0)[2]);
            assertEquals("NA", rows.get(1)[0]);
            assertEquals(1L, rows.get(1)[2]);
        }
    }

    @Test
    void cteWithNonRecursiveQuery() {
        try (Session session = sessionFactory.openSession()) {
            Sale s = from(Sale.class);
            where(s.getAmount()).gte(new BigDecimal("1000.00"));
            Query<Object[]> highValue = select(s.getRegion(), s.getProduct());

            CteQuery<String> cte = HibernateTorpedo
                    .with("high_sales", new String[]{"region", "product"}, highValue)
                    .select("select hs.product from high_sales hs order by hs.product asc", String.class);

            List<String> products = cte.list(session);
            assertEquals(List.of("Laptop Air", "Laptop Pro"), products);
        }
    }

    @Test
    void recursiveCteOnCategoryTree() {
        try (Session session = sessionFactory.openSession()) {
            Category c = from(Category.class);
            where(c.getName()).eq("Tech");
            Query<Object[]> base = select(c.getId(), c.getName());

            CteQuery<String> tree = HibernateTorpedo
                    .withRecursive(
                            "cat_tree",
                            new String[]{"id", "name"},
                            base,
                            "select child.id as id, child.name as name from Category child join cat_tree t on child.parent.id = t.id")
                    .select("select t.name from cat_tree t order by t.name asc", String.class);

            List<String> names = tree.list(session);
            assertEquals(List.of("Gaming Laptops", "Laptops", "Phones", "Tech"), names);
        }
    }

    @Test
    void scopedSessionAndStatelessSessionHelpers() {
        try (Session session = sessionFactory.openSession()) {
            List<Sale> high = HibernateTorpedo.list(Sale.class, session,
                    (ts, s) -> ts.where(s.getAmount()).gte(new BigDecimal("1000.00")));
            assertEquals(2, high.size());

            List<Sale> euRef = HibernateTorpedo.listRef(Sale.class, session, rq -> {
                rq.where(Sale::getRegion).eq("EU");
                rq.orderByAsc(Sale::getProduct);
            });
            assertEquals(List.of("Keyboard", "Laptop Air"), euRef.stream().map(Sale::getProduct).toList());
        }

        try (StatelessSession stateless = sessionFactory.openStatelessSession()) {
            var one = HibernateTorpedo.getRef(Sale.class, stateless,
                    rq -> rq.where(Sale::getProduct).eq("Monitor"));
            assertTrue(one.isPresent());
            assertEquals("NA", one.get().getRegion());
        }
    }
}

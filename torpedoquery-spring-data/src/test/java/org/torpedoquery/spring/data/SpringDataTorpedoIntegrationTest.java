package org.torpedoquery.spring.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.torpedoquery.jpa.Torpedo.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.ref.RefQuery;

import java.util.ArrayList;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;

class SpringDataTorpedoIntegrationTest {

    @Entity(name = "Department")
    static class Department {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id;
        String name;

        @OneToMany(mappedBy = "department")
        List<Employee> employees = new ArrayList<>();

        protected Department() {
        }

        Department(String name) {
            this.name = name;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public List<Employee> getEmployees() {
            return employees;
        }
    }

    @Entity(name = "Employee")
    static class Employee {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id;
        String name;
        Integer rank;
        @ManyToOne
        Department department;

        protected Employee() {
        }

        Employee(String name, Integer rank, Department department) {
            this.name = name;
            this.rank = rank;
            this.department = department;
        }

        public String getName() {
            return name;
        }

        public Integer getRank() {
            return rank;
        }

        public Department getDepartment() {
            return department;
        }
    }

    private static EntityManagerFactory emf;
    private EntityManager em;

    @BeforeAll
    static void init() {
        PersistenceConfiguration config = new PersistenceConfiguration("torpedo-spring-it")
                .managedClass(Department.class)
                .managedClass(Employee.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:torpedo_spring_it;DB_CLOSE_DELAY=-1")
                .property(PersistenceConfiguration.JDBC_USER, "sa")
                .property(PersistenceConfiguration.JDBC_PASSWORD, "")
                .property("hibernate.hbm2ddl.auto", "create-drop");
        emf = Persistence.createEntityManagerFactory(config);

        EntityManager seed = emf.createEntityManager();
        seed.getTransaction().begin();
        Department eng = new Department("Engineering");
        Department sales = new Department("Sales");
        seed.persist(eng);
        seed.persist(sales);

        seed.persist(new Employee("Alice", 2, eng));
        seed.persist(new Employee("Bob", 1, eng));
        seed.persist(new Employee("Charlie", null, sales));
        seed.persist(new Employee("Diana", 3, sales));
        seed.persist(new Employee("Eve", 4, eng));
        seed.getTransaction().commit();
        seed.close();
    }

    @AfterAll
    static void close() {
        if (emf != null) {
            emf.close();
        }
    }

    @BeforeEach
    void openEm() {
        em = emf.createEntityManager();
    }

    @AfterEach
    void closeEm() {
        TorpedoMagic.clear();
        if (em != null && em.isOpen()) {
            em.close();
        }
    }

    @Test
    void findPageWithSortingAndNullHandling() {
        Employee e = from(Employee.class);
        Query<Employee> query = select(e);

        Pageable pageable = PageRequest.of(0, 2,
                Sort.by(Sort.Order.asc("rank").nullsLast()));

        Page<Employee> page = SpringDataTorpedo.findPage(query, em, pageable);
        assertEquals(5, page.getTotalElements());
        assertEquals(3, page.getTotalPages());
        assertEquals(List.of("Bob", "Alice"), page.getContent().stream().map(Employee::getName).toList());

        Employee eLast = from(Employee.class);
        Pageable lastPage = PageRequest.of(2, 2,
                Sort.by(Sort.Order.asc("rank").nullsLast()));
        Page<Employee> last = SpringDataTorpedo.findPage(select(eLast), em, lastPage);
        assertEquals(List.of("Charlie"), last.getContent().stream().map(Employee::getName).toList());
        assertEquals(5, last.getTotalElements());
    }

    @Test
    void findSliceWithJoinedSortMapping() {
        Employee e = from(Employee.class);
        innerJoin(e.getDepartment());
        Query<Employee> query = select(e);

        Pageable p1 = PageRequest.of(0, 3, Sort.by("departmentName", "name"));
        Slice<Employee> slice1 = SpringDataTorpedo.findSlice(query, em, p1,
                Map.of("departmentName", "department_1.name"));
        assertTrue(slice1.hasNext());
        assertEquals(3, slice1.getContent().size());
        assertEquals("Alice", slice1.getContent().get(0).getName());

        Employee e2 = from(Employee.class);
        innerJoin(e2.getDepartment());
        Pageable p2 = PageRequest.of(1, 3, Sort.by("departmentName", "name"));
        Slice<Employee> slice2 = SpringDataTorpedo.findSlice(select(e2), em, p2,
                Map.of("departmentName", "department_1.name"));
        assertFalse(slice2.hasNext());
        assertEquals(2, slice2.getContent().size());
    }

    @Test
    void repositorySupportAndJpaRepositoryImplProvideDropInQueriesAndWindowScrolling() {
        TorpedoJpaRepositoryImpl<Employee, Long> repo = new TorpedoJpaRepositoryImpl<>(Employee.class, em);

        List<Employee> eng = repo.findAllRef(rq -> {
            rq.where(Employee::getName).neq("Charlie");
            rq.orderByAsc(Employee::getName);
        });
        assertEquals(4, eng.size());
        assertEquals(4, repo.countRef(rq -> rq.where(Employee::getName).neq("Charlie")));
        assertTrue(repo.existsRef(rq -> rq.where(Employee::getName).eq("Alice")));

        // Forward Window keyset scrolling (zero OFFSET)
        Sort sort = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
        Window<Employee> w1 = repo.findWindowRef(ScrollPosition.keyset(), 2, sort, rq -> {});
        assertEquals(List.of("Alice", "Bob"), w1.getContent().stream().map(Employee::getName).toList());
        assertTrue(w1.hasNext());

        KeysetScrollPosition pos1 = (KeysetScrollPosition) w1.positionAt(1);
        Window<Employee> w2 = repo.findWindowRef(pos1, 2, sort, rq -> {});
        assertEquals(List.of("Charlie", "Diana"), w2.getContent().stream().map(Employee::getName).toList());
        assertTrue(w2.hasNext());

        // Backward scroll
        Window<Employee> back = repo.findWindowRef(
                ScrollPosition.backward(((KeysetScrollPosition) w2.positionAt(0)).getKeys()), 2, sort, rq -> {});
        assertEquals(List.of("Alice", "Bob"), back.getContent().stream().map(Employee::getName).toList());

        // Offset scroll window
        Window<Employee> off = repo.findWindowRef(ScrollPosition.offset(3), 2, sort, rq -> {});
        assertEquals(List.of("Diana", "Eve"), off.getContent().stream().map(Employee::getName).toList());
        assertFalse(off.hasNext());

        // Automatic two-phase pagination for @OneToMany collection fetch join
        TorpedoRepositorySupport<Department> deptRepo = new TorpedoRepositorySupport<>(Department.class, em);
        Page<Department> deptPage = deptRepo.findPageRef(PageRequest.of(0, 1, Sort.by("name")),
                rq -> rq.root().leftJoinFetchCollection(Department::getEmployees, Employee.class));
        assertEquals(2, deptPage.getTotalElements());
        assertEquals(1, deptPage.getContent().size());
        assertEquals("Engineering", deptPage.getContent().get(0).getName());
        assertEquals(3, deptPage.getContent().get(0).getEmployees().size());
    }
}

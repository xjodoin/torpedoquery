package org.torpedoquery.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.torpedoquery.jpa.TorpedoFunction.asc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.it.model.AddressRecord;
import org.torpedoquery.jpa.it.model.Author;
import org.torpedoquery.jpa.it.model.Book;
import org.torpedoquery.jpa.test.bo.Entity;

class AiAgentErgonomicsTest {

    record SampleRecord(String name) {
    }

    @AfterEach
    void cleanup() {
        TorpedoMagic.clear();
    }

    @Test
    void selfHealingFromNull() {
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.from(null));
        assertTrue(ex.getMessage().contains("Entity class must not be null"), ex.getMessage());
        assertTrue(ex.getMessage().contains("Torpedo.from("), ex.getMessage());
    }

    @Test
    void selfHealingFromFinalClass() {
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.from(String.class));
        assertTrue(ex.getMessage().contains("Cannot proxy final class java.lang.String"), ex.getMessage());
        assertTrue(ex.getMessage().contains("kotlin-jpa"), ex.getMessage());
        assertTrue(ex.getMessage().contains("path("), ex.getMessage());
    }

    @Test
    void selfHealingFromRecordClass() {
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.from(SampleRecord.class));
        assertTrue(ex.getMessage().contains("Cannot proxy final class"), ex.getMessage());
        assertTrue(ex.getMessage().contains("stringPath"), ex.getMessage());
    }

    @Test
    void selfHealingFromEnumOrPrimitive() {
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.from(int.class));
        assertTrue(ex.getMessage().contains("Cannot build a query root"), ex.getMessage());
    }

    @Test
    void selfHealingSelectWithoutActiveRoot() {
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.select("plain"));
        assertTrue(ex.getMessage().contains("Torpedo.query("), ex.getMessage());
        assertTrue(ex.getMessage().contains("Torpedo.from("), ex.getMessage());
    }

    @Test
    void selfHealingUnsupportedNullParameter() {
        Entity e = Torpedo.from(Entity.class);
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.where((Object) null));
        assertTrue(ex.getMessage().contains("Unsupported parameter: null"), ex.getMessage());
        assertTrue(ex.getMessage().contains(".isNull()"), ex.getMessage());
        assertTrue(ex.getMessage().contains("path("), ex.getMessage());
    }

    @Test
    void selfHealingUnsupportedLiteralParameter() {
        Torpedo.from(Entity.class);
        TorpedoQueryException ex = assertThrows(TorpedoQueryException.class, () -> Torpedo.select("literal"));
        assertTrue(ex.getMessage().contains("java.lang.String"), ex.getMessage());
        assertTrue(ex.getMessage().contains("constant(value)"), ex.getMessage());
    }

    @Test
    void stringConditionSupportsComparableOperators() {
        Query<Entity> query = Torpedo.query(Entity.class, (s, e) -> {
            s.where(e.getCode()).gte("A").and(e.getCode()).lt("M");
            return s.select(e);
        });
        assertEquals(
                "select entity_0 from Entity entity_0 where entity_0.code >= :code_1 and entity_0.code < :code_2",
                query.getQuery());
        assertEquals("A", query.getParameters().get("code_1"));
        assertEquals("M", query.getParameters().get("code_2"));
    }

    @Test
    void queryToDebugStringWithAndWithoutParams() {
        Query<Entity> noParams = Torpedo.query(Entity.class, (s, e) -> s.select(e));
        assertEquals("select entity_0 from Entity entity_0", noParams.toDebugString());
        assertFalse(noParams.toDebugString().contains("params="));

        Query<Entity> withParams = Torpedo.query(Entity.class, (s, e) -> {
            s.where(e.getCode()).eq("X1");
            return s.select(e);
        });
        String debug = withParams.toDebugString();
        assertTrue(debug.startsWith("select entity_0 from Entity entity_0 where entity_0.code = :code_1"), debug);
        assertTrue(debug.contains("params={code_1=X1}"), debug);
    }

    @Test
    void sessionIsSelfContainedForSubqueryExistsPathsAndConditions() {
        Query<Author> query = Torpedo.query(Author.class, (s, a) -> {
            Query<Book> sub = s.subquery(Book.class, (sq, b) -> {
                sq.where(b.getAuthor()).eq(a).and(b.getPages()).gt(200);
                return sq.select(b);
            });
            s.when(true, () -> s.exists(sub))
                    .ifPresent("Mon", city -> s.where(s.stringPath(a, Author::getAddress, AddressRecord::city)).ilike().startsWith(city))
                    .ifPresent("   ", ignored -> s.where(a.getName()).eq("IGNORED"));
            s.orderBy(asc(a.getName()));
            return s.select(a);
        });

        String ql = query.getQuery();
        assertTrue(ql.contains("exists ( select book_1 from Book book_1 where book_1.author = author_0 and book_1.pages > :pages_2 )"), ql);
        assertTrue(ql.contains("lower(author_0.address.city) like lower(:city_3)"), ql);
        assertFalse(ql.contains("IGNORED"), ql);
    }

    @Test
    void sessionSupportsNotAndJoinMap() {
        Query<Book> query = Torpedo.query(Book.class, (s, b) -> {
            MapJoin<String, String> meta = s.joinMap(b.getMetadata());
            s.where(s.not(s.condition(meta.key()).eq("draft")));
            return s.select(b);
        });
        String ql = query.getQuery();
        assertTrue(ql.contains("inner join book_0.metadata"), ql);
        assertTrue(ql.contains("not ("), ql);
    }

    @Test
    void sessionSupportsNotExists() {
        Query<Author> query = Torpedo.query(Author.class, (s, a) -> {
            Query<Book> sub = s.subquery(Book.class, (sq, b) -> {
                sq.where(b.getAuthor()).eq(a);
                return sq.select(b);
            });
            s.notExists(sub);
            return s.select(a);
        });
        assertTrue(query.getQuery().contains("not exists ( select book_1 from Book book_1 where book_1.author = author_0 )"),
                query.getQuery());
    }

    @Test
    void inlineCaseWhenInsideSelectPreservesOuterGetter() {
        Query<Object[]> query = Torpedo.query(Book.class, (s, b) -> s.select(
                b.getTitle(),
                TorpedoFunction.<String>caseWhen(s.condition(b.getPages()).gte(500))
                        .then("LONG")
                        .otherwise("STANDARD")
        ));
        String ql = query.getQuery();
        assertTrue(ql.startsWith("select book_0.title, case when book_0.pages >= :pages_1 then"), ql);
        assertEquals(500, query.getParameters().get("pages_1"));
    }
}

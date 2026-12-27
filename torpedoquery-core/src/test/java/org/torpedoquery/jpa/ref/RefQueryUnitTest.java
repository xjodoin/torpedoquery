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
package org.torpedoquery.jpa.ref;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.TorpedoGuard;
import org.torpedoquery.jpa.pagination.KeysetCursor;

import static org.junit.jupiter.api.Assertions.assertThrows;

class RefQueryUnitTest {

    // Final class — ByteBuddy subclass proxying CANNOT handle this!
    static final class FinalArticle {
        private final Long id;
        private final String title;
        private final int views;
        private final FinalAuthor author;
        private final AddressRecord address;
        private final List<String> tags;

        FinalArticle(Long id, String title, int views, FinalAuthor author, AddressRecord address, List<String> tags) {
            this.id = id;
            this.title = title;
            this.views = views;
            this.author = author;
            this.address = address;
            this.tags = tags;
        }

        public Long getId() { return id; }
        public String getTitle() { return title; }
        public int getViews() { return views; }
        public FinalAuthor getAuthor() { return author; }
        public AddressRecord getAddress() { return address; }
        public List<String> getTags() { return tags; }
    }

    static final class FinalAuthor {
        private final String name;
        FinalAuthor(String name) { this.name = name; }
        public String getName() { return name; }
    }

    record AddressRecord(String city, String country) {}

    record ArticleSummary(String title, int views) {}

    @Test
    void worksOnFinalClassAndRecordWithoutProxies() {
        RefQuery<FinalArticle> rq = Torpedo.ref(FinalArticle.class);
        rq.where(FinalArticle::getTitle).ilike().anyEscaped("jpa_3");
        rq.where(FinalArticle::getViews).gte(100);
        rq.where(rq.root().get(FinalArticle::getAddress).then(AddressRecord::city)).eq("Montreal");
        rq.orderBy(rq.root().get(FinalArticle::getViews).desc().nullsLast());

        Query<FinalArticle> query = rq.select();
        String ql = query.getQuery();
        assertTrue(ql.contains("from FinalArticle finalArticle_0"), ql);
        assertTrue(ql.contains("lower(finalArticle_0.title) like lower("), ql);
        assertTrue(ql.contains("escape '\\'"), ql);
        assertTrue(ql.contains("finalArticle_0.views >= :"), ql);
        assertTrue(ql.contains("finalArticle_0.address.city = :"), ql);
        assertTrue(ql.contains("order by finalArticle_0.views desc nulls last"), ql);
        assertEquals(3, query.getParameters().size());
        assertFalse(query.hasCollectionFetchJoin());
    }

    @Test
    void detectsCollectionFetchJoinAndSupportsNonCollectionFetch() {
        RefQuery<FinalArticle> manyToOneFetch = RefQuery.from(FinalArticle.class);
        EntityRef<FinalAuthor> author = manyToOneFetch.root().leftJoinFetch(FinalArticle::getAuthor, FinalAuthor.class);
        manyToOneFetch.where(author, FinalAuthor::getName).eq("Xavier");
        assertFalse(manyToOneFetch.select().hasCollectionFetchJoin());

        RefQuery<FinalArticle> collectionFetch = RefQuery.from(FinalArticle.class);
        collectionFetch.root().leftJoinFetchCollection(FinalArticle::getTags, String.class);
        Query<FinalArticle> q = collectionFetch.select();
        assertTrue(q.hasCollectionFetchJoin());
        assertTrue(q.getQuery().contains("left join fetch finalArticle_0.tags"), q.getQuery());
    }

    @Test
    void supportsConstructorProjectionAndDynamicHelpers() {
        RefQuery<FinalArticle> rq = RefQuery.from(FinalArticle.class);
        rq.ifPresent(" ", (q, s) -> q.where(FinalArticle::getTitle).eq(s));
        rq.ifPresent("Java", (q, s) -> q.where(FinalArticle::getTitle).ilike().anyEscaped(s));
        rq.when(false, q -> q.where(FinalArticle::getViews).gt(9999));

        Query<ArticleSummary> query = rq.selectNew(
                ArticleSummary.class,
                rq.root().get(FinalArticle::getTitle),
                rq.root().get(FinalArticle::getViews));
        String ql = query.getQuery();
        assertTrue(ql.startsWith("select new " + ArticleSummary.class.getName()
                + "(finalArticle_0.title, finalArticle_0.views)"), ql);
        assertEquals(1, query.getParameters().size());
    }

    @Test
    void supportsGroupingAndCorrelatedExistsSubquery() {
        RefQuery<FinalArticle> outer = RefQuery.from(FinalArticle.class);
        RefQuery<FinalAuthor> sub = RefQuery.from(FinalAuthor.class);
        sub.where(FinalAuthor::getName).eq(outer.root().get(FinalArticle::getTitle));
        outer.exists(sub.select());
        outer.groupBy(FinalArticle::getTitle);
        outer.having(outer.root().get(FinalArticle::getViews).count()).gt(1L);

        String ql = outer.getQuery();
        assertTrue(ql.contains("exists ( select finalAuthor_1 from FinalAuthor finalAuthor_1"), ql);
        assertTrue(ql.contains("finalAuthor_1.name = finalArticle_0.title"), ql);
        assertTrue(ql.contains("group by finalArticle_0.title having count(finalArticle_0.views) > :"), ql);
    }

    @Test
    void keysetCursorRoundTripsBase64WithMultipleTypes() {
        KeysetCursor original = KeysetCursor.of(Map.of(
                "pages", 320,
                "title", "Hello\tWorld\n!",
                "id", 42L));
        String token = original.toBase64();
        KeysetCursor decoded = KeysetCursor.fromBase64(token);
        assertEquals(original, decoded);
    }

    @Test
    void torpedoGuardValidatesPoliciesAndRestoresScope() {
        assertEquals(TorpedoGuard.Mode.OFF, TorpedoGuard.getActivePolicy().getMode());
        try (TorpedoGuard.Scope ignored = TorpedoGuard.scoped(TorpedoGuard.Policy.strict())) {
            assertEquals(TorpedoGuard.Mode.STRICT, TorpedoGuard.getActivePolicy().getMode());

            RefQuery<FinalArticle> unbounded = RefQuery.from(FinalArticle.class);
            assertThrows(TorpedoQueryException.class,
                    () -> TorpedoGuard.checkReadQuery(unbounded.select(), true));

            RefQuery<FinalArticle> unescapedLike = RefQuery.from(FinalArticle.class);
            unescapedLike.where(FinalArticle::getTitle).like().any("raw");
            Query<FinalArticle> q = unescapedLike.select().setMaxResults(10);
            assertThrows(TorpedoQueryException.class,
                    () -> TorpedoGuard.checkReadQuery(q, true));

            RefQuery<FinalArticle> safe = RefQuery.from(FinalArticle.class);
            safe.where(FinalArticle::getTitle).ilike().anyEscaped("100%_safe");
            Query<FinalArticle> safeQ = safe.select().setMaxResults(10);
            TorpedoGuard.checkReadQuery(safeQ, true);
        }
        assertEquals(TorpedoGuard.Mode.OFF, TorpedoGuard.getActivePolicy().getMode());
    }
}

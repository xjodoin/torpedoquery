/*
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
package org.torpedoquery.kotlin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Final Kotlin data classes — NO `open` modifier, NO `kotlin-allopen` plugin!
data class KAuthor(val name: String)
data class KAddress(val city: String, val country: String)
data class KArticle(
    val id: Long,
    val title: String,
    val pages: Int,
    val author: KAuthor?,
    val address: KAddress?,
    val tags: List<String>?
)
data class KArticleSummary(val title: String, val pages: Int)

class KotlinDslUnitTest {

    @Test
    fun buildsZeroProxyQueryOnFinalDataClasses() {
        val query = torpedoQuery<KArticle> {
            where {
                ((KArticle::title containsEscaped "jpa_3") and (KArticle::pages between 100..500)) or
                    (KArticle::pages gt 1000)
            }
            orderBy(KArticle::pages.desc().nullsLast(), KArticle::title.asc())
        }

        val ql = query.query
        assertTrue(ql.contains("from KArticle kArticle_0"), ql)
        assertTrue(ql.contains("escape '\\'"), ql)
        assertTrue(ql.contains("between"), ql)
        assertTrue(ql.contains("or"), ql)
        assertTrue(ql.contains("order by kArticle_0.pages desc nulls last,kArticle_0.title asc"), ql)
        assertEquals(4, query.parameters.size)
        assertFalse(query.hasCollectionFetchJoin())
    }

    @Test
    fun supportsJoinsCollectionFetchNestedPathsAndSelectNew() {
        val query = torpedoQuery<KArticle> {
            val author = leftJoin(KArticle::author)
            leftJoinFetchCollection(KArticle::tags)
            where {
                (author.path(KAuthor::name) eq "Xavier") and
                    ((KArticle::address / KAddress::city) eq "Montreal")
            }
            ifPresent<String>(" ") { _ ->
                // blank value skipped
            }
            whenTrue(true) {
                where { KArticle::pages gte 150 }
            }
        }

        assertTrue(query.hasCollectionFetchJoin())
        val ql = query.query
        assertTrue(ql.contains("left join kArticle_0.author kAuthor_1"), ql)
        assertTrue(ql.contains("left join fetch kArticle_0.tags"), ql)
        assertTrue(ql.contains("kArticle_0.address.city = :"), ql)

        val dtoQuery = torpedoSelect<KArticle, KArticleSummary> {
            where { KArticle::title eq "Torpedo" }
            selectNew<KArticleSummary>(KArticle::title, KArticle::pages)
        }
        assertTrue(dtoQuery.query.startsWith("select new ${KArticleSummary::class.java.name}("), dtoQuery.query)
    }

    @Test
    fun supportsCorrelatedExistsSubquery() {
        val query = torpedoQuery<KArticle> {
            val titlePath = path(KArticle::title)
            whereExists<KAuthor> {
                where { KAuthor::name eq titlePath }
            }
        }
        val ql = query.query
        assertTrue(ql.contains("exists ( select kAuthor_1 from KAuthor kAuthor_1"), ql)
        assertTrue(ql.contains("kAuthor_1.name = kArticle_0.title"), ql)
    }
}

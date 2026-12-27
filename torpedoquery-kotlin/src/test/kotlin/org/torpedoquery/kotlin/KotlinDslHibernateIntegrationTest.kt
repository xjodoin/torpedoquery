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

import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.EntityManagerFactory
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import org.hibernate.boot.registry.StandardServiceRegistryBuilder
import org.hibernate.cfg.Configuration
import org.hibernate.cfg.Environment
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.torpedoquery.jpa.TorpedoGuard
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Entity
class KtAuthor(
    var name: String = ""
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
}

@Entity
class KtTag(
    var name: String = ""
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
}

@Entity
class KtBook(
    var title: String = "",
    var pages: Int = 0,
    @ManyToOne
    var author: KtAuthor? = null,
    @ManyToMany
    var tags: MutableList<KtTag> = mutableListOf()
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
}

data class KtBookSummary(val title: String, val pages: Int)

class KotlinDslHibernateIntegrationTest {

    companion object {
        private lateinit var emf: EntityManagerFactory
        private lateinit var em: EntityManager

        @BeforeAll
        @JvmStatic
        fun setUp() {
            val props = Properties().apply {
                put(Environment.JAKARTA_JDBC_DRIVER, "org.h2.Driver")
                put(Environment.JAKARTA_JDBC_URL, "jdbc:h2:mem:torpedo_kt;DB_CLOSE_DELAY=-1")
                put(Environment.JAKARTA_JDBC_USER, "sa")
                put(Environment.JAKARTA_JDBC_PASSWORD, "")
                put(Environment.HBM2DDL_AUTO, "create-drop")
            }
            val cfg = Configuration().apply {
                properties = props
                addAnnotatedClass(KtAuthor::class.java)
                addAnnotatedClass(KtTag::class.java)
                addAnnotatedClass(KtBook::class.java)
            }
            val registry = StandardServiceRegistryBuilder().applySettings(cfg.properties).build()
            emf = cfg.buildSessionFactory(registry)
            em = emf.createEntityManager()

            em.transaction.begin()
            val alice = KtAuthor("Alice").also { em.persist(it) }
            val jpa = KtTag("jpa").also { em.persist(it) }
            val kt = KtTag("kotlin").also { em.persist(it) }
            em.persist(KtBook("Alpha JPA", 200, alice, mutableListOf(jpa, kt)))
            em.persist(KtBook("Beta Kotlin", 200, alice, mutableListOf(kt)))
            em.persist(KtBook("Gamma Native", 350, alice, mutableListOf(jpa)))
            em.transaction.commit()
            em.clear()
        }

        @AfterAll
        @JvmStatic
        fun tearDown() {
            if (::em.isInitialized && em.isOpen) em.close()
            if (::emf.isInitialized && emf.isOpen) emf.close()
        }
    }

    @Test
    fun runsEndToEndWithTwoPhaseAndKeysetPagination() {
        val q = torpedoQuery<KtBook> {
            leftJoinFetchCollection(KtBook::tags)
            where { KtBook::pages gte 200 }
            orderBy(KtBook::title.asc())
        }.setFirstResult(1).setMaxResults(2)

        assertTrue(q.hasCollectionFetchJoin())
        TorpedoGuard.scoped(TorpedoGuard.Policy.strict()).use {
            val page = q.listTwoPhase(em)
            assertEquals(listOf("Beta Kotlin", "Gamma Native"), page.map { it.title })
            assertFalse(page[0].tags.isEmpty())
        }

        val ksPage = torpedoQuery<KtBook> {
            where { KtBook::pages gte 200 }
        }.listKeyset(em, pageSize = 2, cursor = null, KtBook::pages.ascKey(), KtBook::id.ascKey())

        assertEquals(2, ksPage.size)
        assertTrue(ksPage.hasNext())

        val summaries = torpedoSelect<KtBook, KtBookSummary> {
            where { KtBook::title containsEscaped "Kotlin" }
            selectNew<KtBookSummary>(KtBook::title, KtBook::pages)
        }.list(em)
        assertEquals(listOf(KtBookSummary("Beta Kotlin", 200)), summaries)
    }
}

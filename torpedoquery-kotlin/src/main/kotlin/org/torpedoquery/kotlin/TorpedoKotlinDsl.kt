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

import jakarta.persistence.EntityManager
import org.torpedoquery.jpa.Query
import org.torpedoquery.jpa.pagination.KeysetCursor
import org.torpedoquery.jpa.pagination.KeysetOrder
import org.torpedoquery.jpa.pagination.KeysetPage
import org.torpedoquery.jpa.pagination.KeysetPagination
import org.torpedoquery.jpa.ref.EntityRef
import org.torpedoquery.jpa.ref.RefCondition
import org.torpedoquery.jpa.ref.RefOrder
import org.torpedoquery.jpa.ref.RefPath
import org.torpedoquery.jpa.ref.RefQuery
import kotlin.reflect.KProperty1

@DslMarker
annotation class TorpedoDsl

/**
 * Builds a type-safe, zero-proxy TorpedoQuery returning root entity [T].
 * Works on `final` Kotlin classes and `data class`es without `kotlin-allopen`
 * and is GraalVM Native Image compatible.
 */
inline fun <reified T : Any> torpedoQuery(noinline block: KTorpedoQuery<T>.() -> Unit): Query<T> {
    val dsl = KTorpedoQuery(T::class.java)
    dsl.block()
    return dsl.select()
}

/**
 * Builds a type-safe, zero-proxy TorpedoQuery with a custom projection [R]
 * (such as `selectNew<BookSummary>(...)` or single-column selection).
 */
inline fun <reified T : Any, R> torpedoSelect(noinline block: KTorpedoQuery<T>.() -> Query<R>): Query<R> {
    val dsl = KTorpedoQuery(T::class.java)
    return dsl.block()
}

/**
 * Opaque boolean predicate handle inside a Kotlin `where { ... }` block.
 */
class KPredicate internal constructor(
    internal val applyTo: (RefQuery.PredicateScope<*>) -> Unit
)

/**
 * Zero-proxy entity handle exposing Kotlin [KProperty1]-based joins and paths.
 */
@TorpedoDsl
class KEntityRef<E : Any> @PublishedApi internal constructor(
    val ref: EntityRef<E>
) {
    fun <V> path(prop: KProperty1<E, V>): RefPath<V> = ref.path(prop.name)

    operator fun <V> KProperty1<E, V>.unaryPlus(): RefPath<V> = ref.path(this.name)

    operator fun <A : Any, B> KProperty1<E, A?>.div(next: KProperty1<A, B>): RefPath<B> =
        ref.path<A>(this.name).then(next.name)

    operator fun <A : Any, B> RefPath<A?>.div(next: KProperty1<A, B>): RefPath<B> =
        this.then(next.name)

    inline fun <reified C : Any> innerJoin(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.innerJoin(prop.name, C::class.java, false, false))

    inline fun <reified C : Any> innerJoinFetch(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.innerJoin(prop.name, C::class.java, true, false))

    inline fun <reified C : Any> innerJoinCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.innerJoin(prop.name, C::class.java, false, true))

    inline fun <reified C : Any> innerJoinFetchCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.innerJoin(prop.name, C::class.java, true, true))

    inline fun <reified C : Any> leftJoin(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.leftJoin(prop.name, C::class.java, false, false))

    inline fun <reified C : Any> leftJoinFetch(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.leftJoin(prop.name, C::class.java, true, false))

    inline fun <reified C : Any> leftJoinCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.leftJoin(prop.name, C::class.java, false, true))

    inline fun <reified C : Any> leftJoinFetchCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.leftJoin(prop.name, C::class.java, true, true))

    inline fun <reified C : Any> rightJoin(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.rightJoin(prop.name, C::class.java, false, false))

    inline fun <reified C : Any> rightJoinFetch(prop: KProperty1<E, C?>): KEntityRef<C> =
        KEntityRef(ref.rightJoin(prop.name, C::class.java, true, false))

    inline fun <reified C : Any> rightJoinCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.rightJoin(prop.name, C::class.java, false, true))

    inline fun <reified C : Any> rightJoinFetchCollection(prop: KProperty1<E, Collection<C>?>): KEntityRef<C> =
        KEntityRef(ref.rightJoin(prop.name, C::class.java, true, true))

    fun on(block: KWhereScope<E>.() -> KPredicate): KEntityRef<E> {
        val predicate = KWhereScope(this).block()
        ref.on { scope -> predicate.applyTo(scope) }
        return this
    }
}

/**
 * Root Kotlin DSL builder wrapping [RefQuery].
 */
@TorpedoDsl
class KTorpedoQuery<T : Any>(
    private val entityClass: Class<T>
) {
    val refQuery: RefQuery<T> = RefQuery.from(entityClass)
    val root: KEntityRef<T> = KEntityRef(refQuery.root())

    private var distinctRoot: Boolean = false

    fun distinct() {
        distinctRoot = true
    }

    // ---- Joins on root ----

    inline fun <reified C : Any> innerJoin(prop: KProperty1<T, C?>): KEntityRef<C> = root.innerJoin(prop)
    inline fun <reified C : Any> innerJoinFetch(prop: KProperty1<T, C?>): KEntityRef<C> = root.innerJoinFetch(prop)
    inline fun <reified C : Any> innerJoinCollection(prop: KProperty1<T, Collection<C>?>): KEntityRef<C> =
        root.innerJoinCollection(prop)

    inline fun <reified C : Any> innerJoinFetchCollection(prop: KProperty1<T, Collection<C>?>): KEntityRef<C> =
        root.innerJoinFetchCollection(prop)

    inline fun <reified C : Any> leftJoin(prop: KProperty1<T, C?>): KEntityRef<C> = root.leftJoin(prop)
    inline fun <reified C : Any> leftJoinFetch(prop: KProperty1<T, C?>): KEntityRef<C> = root.leftJoinFetch(prop)
    inline fun <reified C : Any> leftJoinCollection(prop: KProperty1<T, Collection<C>?>): KEntityRef<C> =
        root.leftJoinCollection(prop)

    inline fun <reified C : Any> leftJoinFetchCollection(prop: KProperty1<T, Collection<C>?>): KEntityRef<C> =
        root.leftJoinFetchCollection(prop)

    inline fun <reified C : Any> rightJoin(prop: KProperty1<T, C?>): KEntityRef<C> = root.rightJoin(prop)
    inline fun <reified C : Any> rightJoinFetch(prop: KProperty1<T, C?>): KEntityRef<C> = root.rightJoinFetch(prop)

    // ---- Where & Dynamic Helpers ----

    fun where(block: KWhereScope<T>.() -> KPredicate) {
        val predicate = KWhereScope(root).block()
        refQuery.where { scope -> predicate.applyTo(scope) }
    }

    fun <V> ifPresent(value: V?, action: KTorpedoQuery<T>.(V) -> Unit) {
        if (value == null) return
        if (value is String && value.isBlank()) return
        if (value is Collection<*> && value.isEmpty()) return
        this.action(value)
    }

    fun whenTrue(condition: Boolean, action: KTorpedoQuery<T>.() -> Unit) {
        if (condition) {
            this.action()
        }
    }

    fun exists(subQuery: Query<*>) {
        refQuery.exists(subQuery)
    }

    fun notExists(subQuery: Query<*>) {
        refQuery.notExists(subQuery)
    }

    inline fun <reified S : Any> whereExists(noinline block: KTorpedoQuery<S>.() -> Unit) {
        val sub = KTorpedoQuery(S::class.java)
        sub.block()
        exists(sub.select())
    }

    inline fun <reified S : Any> whereNotExists(noinline block: KTorpedoQuery<S>.() -> Unit) {
        val sub = KTorpedoQuery(S::class.java)
        sub.block()
        notExists(sub.select())
    }

    // ---- Order By & Group By ----

    fun KProperty1<T, *>.asc(): RefOrder = refQuery.root().path<Any>(this.name).asc()
    fun KProperty1<T, *>.desc(): RefOrder = refQuery.root().path<Any>(this.name).desc()

    fun <E : Any> KEntityRef<E>.asc(prop: KProperty1<E, *>): RefOrder = ref.path<Any>(prop.name).asc()
    fun <E : Any> KEntityRef<E>.desc(prop: KProperty1<E, *>): RefOrder = ref.path<Any>(prop.name).desc()

    fun orderBy(vararg orders: RefOrder) {
        refQuery.orderBy(*orders)
    }

    fun groupBy(vararg props: KProperty1<T, *>) {
        val paths = props.map { refQuery.root().path<Any>(it.name) }.toTypedArray()
        refQuery.groupBy(*paths)
    }

    fun groupBy(vararg paths: RefPath<*>) {
        refQuery.groupBy(*paths)
    }

    // ---- Projections ----

    fun select(): Query<T> = if (distinctRoot) refQuery.selectDistinct() else refQuery.select()

    fun <R> select(path: RefPath<R>, resultType: Class<R>): Query<R> = refQuery.select(path, resultType)

    inline fun <reified R> select(path: RefPath<R>): Query<R> = refQuery.select(path, R::class.java)

    inline fun <reified R> select(prop: KProperty1<T, R>): Query<R> =
        refQuery.select(refQuery.root().path(prop.name), R::class.java)

    inline fun <reified R : Any> selectNew(vararg props: KProperty1<T, *>): Query<R> {
        val paths = props.map { refQuery.root().path<Any>(it.name) }.toTypedArray()
        return refQuery.selectNew(R::class.java, *paths)
    }

    inline fun <reified R : Any> selectNew(vararg paths: RefPath<*>): Query<R> =
        refQuery.selectNew(R::class.java, *paths)

    fun <V> path(prop: KProperty1<T, V>): RefPath<V> = root.path(prop)
}

/**
 * Predicate DSL scope supporting infix comparisons, wildcard-safe `LIKE`/`ILIKE`,
 * ranges, collection checks, and boolean combinators (`and`, `or`, `not`).
 */
@TorpedoDsl
class KWhereScope<T : Any> internal constructor(
    private val root: KEntityRef<T>
) {
    private fun <V> RefPath<V>.predicate(configure: (RefCondition<V>) -> Unit): KPredicate {
        val path = this
        return KPredicate { scope ->
            @Suppress("UNCHECKED_CAST")
            val cond = (scope as RefQuery.PredicateScope<Any>).where(path)
            configure(cond)
        }
    }

    private fun <V> KProperty1<T, V>.toPath(): RefPath<V> = root.ref.path(this.name)

    operator fun <A : Any, B> KProperty1<T, A?>.div(next: KProperty1<A, B>): RefPath<B> =
        root.ref.path<A>(this.name).then(next.name)

    operator fun <A : Any, B> RefPath<A?>.div(next: KProperty1<A, B>): RefPath<B> =
        this.then(next.name)

    // ---- Boolean combinators ----

    infix fun KPredicate.and(other: KPredicate): KPredicate = KPredicate { scope ->
        scope.and { nested ->
            this.applyTo(nested)
            other.applyTo(nested)
        }
    }

    infix fun KPredicate.or(other: KPredicate): KPredicate = KPredicate { scope ->
        val left = this
        scope.and { outer ->
            left.applyTo(outer)
            outer.or { right -> other.applyTo(right) }
        }
    }

    fun not(predicate: KPredicate): KPredicate = KPredicate { scope ->
        scope.not { nested -> predicate.applyTo(nested) }
    }

    // ---- Equality & Nullability (KProperty1) ----

    infix fun <V> KProperty1<T, V>.eq(value: V): KPredicate = toPath() eq value
    infix fun <V> KProperty1<T, V>.eq(other: RefPath<V>): KPredicate = toPath() eq other
    infix fun <V> KProperty1<T, V>.neq(value: V): KPredicate = toPath() neq value
    infix fun KProperty1<T, String?>.eqIgnoreCase(value: String): KPredicate = toPath() eqIgnoreCase value
    fun <V> KProperty1<T, V>.isNull(): KPredicate = toPath().isNull()
    fun <V> KProperty1<T, V>.isNotNull(): KPredicate = toPath().isNotNull()

    // ---- Equality & Nullability (RefPath) ----

    infix fun <V> RefPath<V>.eq(value: V): KPredicate = predicate { it.eq(value) }
    infix fun <V> RefPath<V>.eq(other: RefPath<V>): KPredicate = predicate { it.eq(other) }
    infix fun <V> RefPath<V>.neq(value: V): KPredicate = predicate { it.neq(value) }
    infix fun RefPath<String?>.eqIgnoreCase(value: String): KPredicate = predicate { it.eqIgnoreCase(value) }
    fun <V> RefPath<V>.isNull(): KPredicate = predicate { it.isNull() }
    fun <V> RefPath<V>.isNotNull(): KPredicate = predicate { it.isNotNull() }

    // ---- Comparisons & Ranges (KProperty1) ----

    infix fun <V : Comparable<V>> KProperty1<T, V?>.gt(value: V): KPredicate = toPath() gt value
    infix fun <V : Comparable<V>> KProperty1<T, V?>.gte(value: V): KPredicate = toPath() gte value
    infix fun <V : Comparable<V>> KProperty1<T, V?>.lt(value: V): KPredicate = toPath() lt value
    infix fun <V : Comparable<V>> KProperty1<T, V?>.lte(value: V): KPredicate = toPath() lte value
    infix fun <V : Comparable<V>> KProperty1<T, V?>.between(range: ClosedRange<V>): KPredicate = toPath() between range

    // ---- Comparisons & Ranges (RefPath) ----

    infix fun <V : Comparable<V>> RefPath<V?>.gt(value: V): KPredicate = predicate { it.gt(value) }
    infix fun <V : Comparable<V>> RefPath<V?>.gte(value: V): KPredicate = predicate { it.gte(value) }
    infix fun <V : Comparable<V>> RefPath<V?>.lt(value: V): KPredicate = predicate { it.lt(value) }
    infix fun <V : Comparable<V>> RefPath<V?>.lte(value: V): KPredicate = predicate { it.lte(value) }
    infix fun <V : Comparable<V>> RefPath<V?>.between(range: ClosedRange<V>): KPredicate =
        predicate { it.between(range.start, range.endInclusive) }

    // ---- Set Membership ----

    infix fun <V> KProperty1<T, V>.inList(values: Collection<V>): KPredicate = toPath() inList values
    infix fun <V> KProperty1<T, V>.notInList(values: Collection<V>): KPredicate = toPath() notInList values
    infix fun <V> RefPath<V>.inList(values: Collection<V>): KPredicate = predicate { it.`in`(values) }
    infix fun <V> RefPath<V>.notInList(values: Collection<V>): KPredicate = predicate { it.notIn(values) }

    // ---- LIKE / ILIKE (KProperty1) ----

    infix fun KProperty1<T, String?>.like(pattern: String): KPredicate = toPath() like pattern
    infix fun KProperty1<T, String?>.notLike(pattern: String): KPredicate = toPath() notLike pattern
    infix fun KProperty1<T, String?>.ilike(pattern: String): KPredicate = toPath() ilike pattern
    infix fun KProperty1<T, String?>.containsEscaped(substring: String): KPredicate = toPath() containsEscaped substring
    infix fun KProperty1<T, String?>.startsWithEscaped(prefix: String): KPredicate = toPath() startsWithEscaped prefix
    infix fun KProperty1<T, String?>.endsWithEscaped(suffix: String): KPredicate = toPath() endsWithEscaped suffix

    // ---- LIKE / ILIKE (RefPath) ----

    infix fun RefPath<String?>.like(pattern: String): KPredicate = predicate { it.like(pattern) }
    infix fun RefPath<String?>.notLike(pattern: String): KPredicate = predicate { it.notLike(pattern) }
    infix fun RefPath<String?>.ilike(pattern: String): KPredicate = predicate { it.ilike(pattern) }
    infix fun RefPath<String?>.containsEscaped(substring: String): KPredicate =
        predicate { it.ilike().anyEscaped(substring) }

    infix fun RefPath<String?>.startsWithEscaped(prefix: String): KPredicate =
        predicate { it.ilike().startsWithEscaped(prefix) }

    infix fun RefPath<String?>.endsWithEscaped(suffix: String): KPredicate =
        predicate { it.ilike().endsWithEscaped(suffix) }

    // ---- Collections ----

    fun <E> KProperty1<T, Collection<E>?>.isEmptyCollection(): KPredicate = toPath().isEmptyCollection()
    fun <E> KProperty1<T, Collection<E>?>.isNotEmptyCollection(): KPredicate = toPath().isNotEmptyCollection()
    fun <E> RefPath<Collection<E>?>.isEmptyCollection(): KPredicate = predicate { it.isEmpty() }
    fun <E> RefPath<Collection<E>?>.isNotEmptyCollection(): KPredicate = predicate { it.isNotEmpty() }

    // ---- Path helpers for joined entities ----

    fun <E : Any, V> KEntityRef<E>.path(prop: KProperty1<E, V>): RefPath<V> = this.ref.path(prop.name)
}

/**
 * Type-safe keyset order key built from a Kotlin [KProperty1].
 */
fun <T> KProperty1<T, *>.ascKey(): KeysetOrder = KeysetOrder.asc(this.name)

fun <T> KProperty1<T, *>.descKey(): KeysetOrder = KeysetOrder.desc(this.name)

/**
 * Kotlin extension executing keyset / cursor pagination on any single-root [Query].
 */
fun <T> Query<T>.listKeyset(
    entityManager: EntityManager,
    pageSize: Int,
    cursor: KeysetCursor? = null,
    vararg orders: KeysetOrder
): KeysetPage<T> = KeysetPagination.fetch(this, entityManager, pageSize, cursor, *orders)

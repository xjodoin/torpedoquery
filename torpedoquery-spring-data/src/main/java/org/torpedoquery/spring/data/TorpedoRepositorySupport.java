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
package org.torpedoquery.spring.data;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.TorpedoSession;
import org.torpedoquery.jpa.ref.RefQuery;

/**
 * Reusable standalone implementation of {@link TorpedoRepository} that can be
 * subclassed as a Spring Data custom fragment (e.g.
 * {@code class BookRepositoryImpl extends TorpedoRepositorySupport<Book>}) or
 * used directly in services and tests.
 *
 * @param <T> domain entity type
 */
public class TorpedoRepositorySupport<T> implements TorpedoRepository<T> {

    private final Class<T> entityClass;
    private final EntityManager entityManager;

    public TorpedoRepositorySupport(Class<T> entityClass, EntityManager entityManager) {
        this.entityClass = Objects.requireNonNull(entityClass, "entityClass must not be null");
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager must not be null");
    }

    protected Class<T> getEntityClass() {
        return entityClass;
    }

    protected EntityManager getEntityManager() {
        return entityManager;
    }

    private Query<T> buildQuery(BiConsumer<TorpedoSession, T> querySpec) {
        try (TorpedoSession session = Torpedo.session()) {
            T root = session.from(entityClass);
            querySpec.accept(session, root);
            return session.select(root);
        }
    }

    private Query<T> buildRefQuery(Consumer<RefQuery<T>> querySpec) {
        RefQuery<T> rq = RefQuery.from(entityClass);
        querySpec.accept(rq);
        return rq.select();
    }

    @Override
    public List<T> findAll(BiConsumer<TorpedoSession, T> querySpec) {
        return buildQuery(querySpec).list(entityManager);
    }

    @Override
    public List<T> findAllRef(Consumer<RefQuery<T>> querySpec) {
        return buildRefQuery(querySpec).list(entityManager);
    }

    @Override
    public Optional<T> findOne(BiConsumer<TorpedoSession, T> querySpec) {
        return buildQuery(querySpec).get(entityManager);
    }

    @Override
    public Optional<T> findOneRef(Consumer<RefQuery<T>> querySpec) {
        return buildRefQuery(querySpec).get(entityManager);
    }

    @Override
    public Page<T> findPage(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec) {
        return SpringDataTorpedo.findPage(buildQuery(querySpec), entityManager, pageable);
    }

    @Override
    public Page<T> findPageRef(Pageable pageable, Consumer<RefQuery<T>> querySpec) {
        return SpringDataTorpedo.findPage(buildRefQuery(querySpec), entityManager, pageable);
    }

    @Override
    public Slice<T> findSlice(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec) {
        return SpringDataTorpedo.findSlice(buildQuery(querySpec), entityManager, pageable);
    }

    @Override
    public Slice<T> findSliceRef(Pageable pageable, Consumer<RefQuery<T>> querySpec) {
        return SpringDataTorpedo.findSlice(buildRefQuery(querySpec), entityManager, pageable);
    }

    @Override
    public Window<T> findWindow(ScrollPosition position, int limit, Sort sort, BiConsumer<TorpedoSession, T> querySpec) {
        return SpringDataTorpedo.findWindow(buildQuery(querySpec), entityManager, position, limit, sort);
    }

    @Override
    public Window<T> findWindowRef(ScrollPosition position, int limit, Sort sort, Consumer<RefQuery<T>> querySpec) {
        return SpringDataTorpedo.findWindow(buildRefQuery(querySpec), entityManager, position, limit, sort);
    }

    @Override
    public long count(BiConsumer<TorpedoSession, T> querySpec) {
        return buildQuery(querySpec).count(entityManager);
    }

    @Override
    public long countRef(Consumer<RefQuery<T>> querySpec) {
        return buildRefQuery(querySpec).count(entityManager);
    }

    @Override
    public boolean exists(BiConsumer<TorpedoSession, T> querySpec) {
        return buildQuery(querySpec).exists(entityManager);
    }

    @Override
    public boolean existsRef(Consumer<RefQuery<T>> querySpec) {
        return buildRefQuery(querySpec).exists(entityManager);
    }

    @Override
    public <R> List<R> query(Function<TorpedoSession, Query<R>> queryBuilder) {
        try (TorpedoSession session = Torpedo.session()) {
            return queryBuilder.apply(session).list(entityManager);
        }
    }

    @Override
    public <R> Page<R> queryPage(Pageable pageable, Function<TorpedoSession, Query<R>> queryBuilder) {
        try (TorpedoSession session = Torpedo.session()) {
            return SpringDataTorpedo.findPage(queryBuilder.apply(session), entityManager, pageable);
        }
    }
}

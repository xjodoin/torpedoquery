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
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.TorpedoSession;
import org.torpedoquery.jpa.ref.RefQuery;

/**
 * Drop-in Spring Data JPA 4 {@code repositoryBaseClass} providing full
 * {@link TorpedoRepository} support to every repository interface without
 * writing boilerplate implementation classes.
 *
 * <pre>{@code
 * @SpringBootApplication
 * @EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)
 * public class Application { ... }
 *
 * public interface BookRepository extends TorpedoJpaRepository<Book, Long> { }
 * }</pre>
 *
 * @param <T>  domain entity type
 * @param <ID> identifier type
 */
public class TorpedoJpaRepositoryImpl<T, ID> extends SimpleJpaRepository<T, ID> implements TorpedoJpaRepository<T, ID> {

    private final TorpedoRepositorySupport<T> support;

    public TorpedoJpaRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        this.support = new TorpedoRepositorySupport<>(entityInformation.getJavaType(), entityManager);
    }

    public TorpedoJpaRepositoryImpl(Class<T> domainClass, EntityManager entityManager) {
        super(domainClass, entityManager);
        this.support = new TorpedoRepositorySupport<>(domainClass, entityManager);
    }

    @Override
    public List<T> findAll(BiConsumer<TorpedoSession, T> querySpec) {
        return support.findAll(querySpec);
    }

    @Override
    public List<T> findAllRef(Consumer<RefQuery<T>> querySpec) {
        return support.findAllRef(querySpec);
    }

    @Override
    public Optional<T> findOne(BiConsumer<TorpedoSession, T> querySpec) {
        return support.findOne(querySpec);
    }

    @Override
    public Optional<T> findOneRef(Consumer<RefQuery<T>> querySpec) {
        return support.findOneRef(querySpec);
    }

    @Override
    public Page<T> findPage(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec) {
        return support.findPage(pageable, querySpec);
    }

    @Override
    public Page<T> findPageRef(Pageable pageable, Consumer<RefQuery<T>> querySpec) {
        return support.findPageRef(pageable, querySpec);
    }

    @Override
    public Slice<T> findSlice(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec) {
        return support.findSlice(pageable, querySpec);
    }

    @Override
    public Slice<T> findSliceRef(Pageable pageable, Consumer<RefQuery<T>> querySpec) {
        return support.findSliceRef(pageable, querySpec);
    }

    @Override
    public Window<T> findWindow(ScrollPosition position, int limit, Sort sort, BiConsumer<TorpedoSession, T> querySpec) {
        return support.findWindow(position, limit, sort, querySpec);
    }

    @Override
    public Window<T> findWindowRef(ScrollPosition position, int limit, Sort sort, Consumer<RefQuery<T>> querySpec) {
        return support.findWindowRef(position, limit, sort, querySpec);
    }

    @Override
    public long count(BiConsumer<TorpedoSession, T> querySpec) {
        return support.count(querySpec);
    }

    @Override
    public long countRef(Consumer<RefQuery<T>> querySpec) {
        return support.countRef(querySpec);
    }

    @Override
    public boolean exists(BiConsumer<TorpedoSession, T> querySpec) {
        return support.exists(querySpec);
    }

    @Override
    public boolean existsRef(Consumer<RefQuery<T>> querySpec) {
        return support.existsRef(querySpec);
    }

    @Override
    public <R> List<R> query(Function<TorpedoSession, Query<R>> queryBuilder) {
        return support.query(queryBuilder);
    }

    @Override
    public <R> Page<R> queryPage(Pageable pageable, Function<TorpedoSession, Query<R>> queryBuilder) {
        return support.queryPage(pageable, queryBuilder);
    }
}

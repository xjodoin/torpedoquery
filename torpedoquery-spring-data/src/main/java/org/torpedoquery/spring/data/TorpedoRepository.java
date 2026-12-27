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

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.TorpedoSession;
import org.torpedoquery.jpa.ref.RefQuery;

/**
 * Drop-in Spring Data JPA 4 repository fragment exposing TorpedoQuery queries
 * directly on repository interfaces without injecting {@code EntityManager}.
 *
 * <p>Supports both scoped proxy queries ({@link TorpedoSession}) and zero-proxy,
 * GraalVM-native {@link RefQuery} lambdas.</p>
 *
 * @param <T> domain entity type
 */
public interface TorpedoRepository<T> {

    List<T> findAll(BiConsumer<TorpedoSession, T> querySpec);

    List<T> findAllRef(Consumer<RefQuery<T>> querySpec);

    Optional<T> findOne(BiConsumer<TorpedoSession, T> querySpec);

    Optional<T> findOneRef(Consumer<RefQuery<T>> querySpec);

    Page<T> findPage(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec);

    Page<T> findPageRef(Pageable pageable, Consumer<RefQuery<T>> querySpec);

    Slice<T> findSlice(Pageable pageable, BiConsumer<TorpedoSession, T> querySpec);

    Slice<T> findSliceRef(Pageable pageable, Consumer<RefQuery<T>> querySpec);

    Window<T> findWindow(ScrollPosition position, int limit, Sort sort, BiConsumer<TorpedoSession, T> querySpec);

    Window<T> findWindowRef(ScrollPosition position, int limit, Sort sort, Consumer<RefQuery<T>> querySpec);

    long count(BiConsumer<TorpedoSession, T> querySpec);

    long countRef(Consumer<RefQuery<T>> querySpec);

    boolean exists(BiConsumer<TorpedoSession, T> querySpec);

    boolean existsRef(Consumer<RefQuery<T>> querySpec);

    <R> List<R> query(Function<TorpedoSession, Query<R>> queryBuilder);

    <R> Page<R> queryPage(Pageable pageable, Function<TorpedoSession, Query<R>> queryBuilder);
}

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
package org.torpedoquery.kotlin;

import org.torpedoquery.jpa.ref.RefQuery;

/**
 * Java-visible entry-point reference and Javadoc anchor for the
 * {@code torpedoquery-kotlin} module.
 *
 * <p>From Kotlin, import top-level DSL functions from
 * {@code org.torpedoquery.kotlin}:</p>
 * <pre>{@code
 * val query = torpedoQuery<Book> {
 *     where {
 *         (Book::title containsEscaped "jpa") and (Book::pages gte 200)
 *     }
 *     orderBy(Book::publishedDate.desc().nullsLast())
 * }
 * }</pre>
 *
 * <p>Because the DSL delegates directly to {@link RefQuery}, it creates zero
 * ByteBuddy proxies, works on {@code final} Kotlin {@code data class}es without
 * {@code kotlin-allopen}, and is GraalVM Native Image compatible.</p>
 */
public final class TorpedoKotlin {

    private TorpedoKotlin() {
    }

    /**
     * Delegates to {@link RefQuery#from(Class)}.
     *
     * @param entityClass root entity class
     * @param <T>         entity type
     * @return zero-proxy {@link RefQuery}
     */
    public static <T> RefQuery<T> from(Class<T> entityClass) {
        return RefQuery.from(entityClass);
    }
}

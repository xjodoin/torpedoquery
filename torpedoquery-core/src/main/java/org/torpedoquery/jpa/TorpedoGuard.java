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
package org.torpedoquery.jpa;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;

import org.torpedoquery.core.TorpedoQueryException;

/**
 * Configurable runtime query guardrails designed to catch common JPA/Hibernate
 * and AI-generated query footguns before they hit production databases:
 * <ul>
 *     <li>Collection {@code join fetch} combined with {@code setMaxResults}/{@code setFirstResult}
 *         (prevents Hibernate {@code HHH90003004} in-memory pagination; directs callers to
 *         {@link Query#listTwoPhase(jakarta.persistence.EntityManager)}).</li>
 *     <li>Unbounded read queries without {@code setMaxResults(...)}.</li>
 *     <li>Oversized {@code setMaxResults(...)} exceeding {@code maxPageSize}.</li>
 *     <li>Unescaped {@code LIKE}/{@code ILIKE} predicates missing {@code ESCAPE}.</li>
 * </ul>
 *
 * <p>Note: Unfiltered bulk {@code DELETE} and {@code UPDATE} protection is
 * enforced directly on {@link DeleteQuery#execute} and {@link UpdateQuery#execute}
 * regardless of this policy unless {@code .allowUnfiltered()} is explicitly called.</p>
 */
public final class TorpedoGuard {

    private static final Logger LOGGER = System.getLogger(TorpedoGuard.class.getName());

    private static volatile Policy defaultPolicy = Policy.off();
    private static final ThreadLocal<Policy> scopedPolicy = new ThreadLocal<>();

    private TorpedoGuard() {
    }

    /**
     * Action taken when a guardrail rule is violated.
     */
    public enum Mode {
        OFF,
        WARN,
        STRICT
    }

    /**
     * Immutable guardrail policy.
     */
    public static final class Policy {
        private final Mode mode;
        private final boolean forbidCollectionFetchPagination;
        private final boolean requirePagination;
        private final boolean requireEscapedLike;
        private final Integer maxPageSize;

        private Policy(Mode mode,
                       boolean forbidCollectionFetchPagination,
                       boolean requirePagination,
                       boolean requireEscapedLike,
                       Integer maxPageSize) {
            this.mode = Objects.requireNonNull(mode, "mode must not be null");
            this.forbidCollectionFetchPagination = forbidCollectionFetchPagination;
            this.requirePagination = requirePagination;
            this.requireEscapedLike = requireEscapedLike;
            this.maxPageSize = maxPageSize;
        }

        public static Policy off() {
            return new Policy(Mode.OFF, false, false, false, null);
        }

        public static Policy warn() {
            return new Policy(Mode.WARN, true, false, false, null);
        }

        public static Policy strict() {
            return new Policy(Mode.STRICT, true, true, true, null);
        }

        public static Builder builder(Mode mode) {
            return new Builder(mode);
        }

        public Mode getMode() {
            return mode;
        }

        public boolean isForbidCollectionFetchPagination() {
            return forbidCollectionFetchPagination;
        }

        public boolean isRequirePagination() {
            return requirePagination;
        }

        public boolean isRequireEscapedLike() {
            return requireEscapedLike;
        }

        public Integer getMaxPageSize() {
            return maxPageSize;
        }

        public static final class Builder {
            private final Mode mode;
            private boolean forbidCollectionFetchPagination = true;
            private boolean requirePagination = false;
            private boolean requireEscapedLike = false;
            private Integer maxPageSize;

            Builder(Mode mode) {
                this.mode = Objects.requireNonNull(mode, "mode must not be null");
            }

            public Builder forbidCollectionFetchPagination(boolean enabled) {
                this.forbidCollectionFetchPagination = enabled;
                return this;
            }

            public Builder requirePagination(boolean enabled) {
                this.requirePagination = enabled;
                return this;
            }

            public Builder requireEscapedLike(boolean enabled) {
                this.requireEscapedLike = enabled;
                return this;
            }

            public Builder maxPageSize(Integer maxPageSize) {
                if (maxPageSize != null && maxPageSize <= 0) {
                    throw new IllegalArgumentException("maxPageSize must be positive");
                }
                this.maxPageSize = maxPageSize;
                return this;
            }

            public Policy build() {
                return new Policy(mode, forbidCollectionFetchPagination, requirePagination, requireEscapedLike, maxPageSize);
            }
        }
    }

    /**
     * Handle restoring the previous thread-scoped policy when closed.
     */
    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    public static Policy getDefaultPolicy() {
        return defaultPolicy;
    }

    public static void setDefaultPolicy(Policy policy) {
        defaultPolicy = Objects.requireNonNull(policy, "policy must not be null");
    }

    public static Policy getActivePolicy() {
        Policy scoped = scopedPolicy.get();
        return scoped != null ? scoped : defaultPolicy;
    }

    public static void reset() {
        defaultPolicy = Policy.off();
        scopedPolicy.remove();
    }

    /**
     * Activates {@code policy} on the current thread until the returned
     * {@link Scope} is closed (ideal for tests and request filters).
     *
     * @param policy temporary guardrail policy
     * @return closeable scope restoring the previous policy
     */
    public static Scope scoped(Policy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        Policy previous = scopedPolicy.get();
        scopedPolicy.set(policy);
        return () -> {
            if (previous == null) {
                scopedPolicy.remove();
            } else {
                scopedPolicy.set(previous);
            }
        };
    }

    /**
     * Validates a read query against the active {@link Policy}.
     *
     * @param query                       the query being executed
     * @param checkCollectionFetchPaging  {@code false} when called from safe two-phase pagination
     */
    public static void checkReadQuery(Query<?> query, boolean checkCollectionFetchPaging) {
        Policy policy = getActivePolicy();
        if (policy.mode == Mode.OFF) {
            return;
        }
        if (checkCollectionFetchPaging
                && policy.forbidCollectionFetchPagination
                && query.hasCollectionFetchJoin()
                && (query.getMaxResults() != null || query.getFirstResult() != null)) {
            report(policy.mode,
                    "Collection join fetch combined with pagination (setFirstResult/setMaxResults) triggers "
                            + "Hibernate HHH90003004 in-memory pagination. Use query.listTwoPhase(entityManager) "
                            + "or SpringDataTorpedo.findPage(...) instead.");
        }
        if (policy.requirePagination && query.getMaxResults() == null) {
            report(policy.mode,
                    "Unbounded query execution without setMaxResults(...). Add setMaxResults(limit), "
                            + "use query.listKeyset(...), or disable requirePagination in TorpedoGuard.");
        }
        if (policy.maxPageSize != null && query.getMaxResults() != null && query.getMaxResults() > policy.maxPageSize) {
            report(policy.mode,
                    "Requested page size " + query.getMaxResults() + " exceeds TorpedoGuard maxPageSize "
                            + policy.maxPageSize + ".");
        }
        if (policy.requireEscapedLike
                && query.getRootQueryBuilder() != null
                && query.getRootQueryBuilder().hasUnescapedLike()) {
            report(policy.mode,
                    "Unescaped LIKE/ILIKE predicate detected. Use .anyEscaped(...), .startsWithEscaped(...), "
                            + ".endsWithEscaped(...), or .escape('\\\\') to avoid wildcard injection.");
        }
    }

    private static void report(Mode mode, String message) {
        if (mode == Mode.STRICT) {
            throw new TorpedoQueryException("TorpedoGuard violation: " + message);
        }
        LOGGER.log(Level.WARNING, "TorpedoGuard warning: {0}", message);
    }
}

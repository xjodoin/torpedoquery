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

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Combined Spring Data JPA 4 repository interface extending both
 * {@link JpaRepository} and {@link TorpedoRepository}.
 *
 * <p>Activate globally in Spring Boot 4 / Spring Data JPA 4 with:</p>
 * <pre>{@code
 * @EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)
 * }</pre>
 *
 * @param <T>  domain entity type
 * @param <ID> identifier type
 */
@NoRepositoryBean
public interface TorpedoJpaRepository<T, ID> extends JpaRepository<T, ID>, TorpedoRepository<T> {
}

# Installation

TorpedoQuery **3.1.0** targets **Java 17+**, **Jakarta Persistence 3.2**, and works with **Hibernate ORM 6.6 / 7.x**, **Spring Data JPA 4.x**, and any compliant JPA 3.2 provider.

## Maven

```xml
<!-- Core: pure Jakarta Persistence 3.2 (zero Hibernate dependency) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>org.torpedoquery</artifactId>
    <version>3.1.0</version>
</dependency>
```

Optional modules:

```xml
<!-- Hibernate ORM 7 extensions (CTEs, window functions, FILTER, ilike, StatelessSession) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-hibernate</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Spring Data JPA 4 repository fragment & adapters (Page, Slice, Window, Sort) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-spring-data</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Zero-proxy, GraalVM-native Kotlin KProperty1 DSL -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-kotlin</artifactId>
    <version>3.1.0</version>
</dependency>
```

## Gradle

```kotlin
dependencies {
    implementation("org.torpedoquery:org.torpedoquery:3.1.0")
    // Optional modules:
    implementation("org.torpedoquery:torpedoquery-hibernate:3.1.0")
    implementation("org.torpedoquery:torpedoquery-spring-data:3.1.0")
    implementation("org.torpedoquery:torpedoquery-kotlin:3.1.0")
}
```

## Requirements

- Java 17 or higher
- Jakarta Persistence 3.2 API (`jakarta.persistence-api`)
- A JPA provider (Hibernate ORM 7.x recommended)
- Kotlin 2.x stdlib (only for `torpedoquery-kotlin`)

## Next Steps

Continue to the [Quick Start Guide](quick-start.md).

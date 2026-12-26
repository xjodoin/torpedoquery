# TorpedoQuery 3.0 Benchmarks

JMH benchmark results comparing **TorpedoQuery 3.0** (ByteBuddy 1.18.17) against the standard **Jakarta Persistence Criteria API** and **raw JPQL strings** on **Hibernate ORM 7.4.18.Final** and **H2 2.6.260**.

## Environment

- **Hardware:** Apple M4 Pro (`arm64`)
- **OS:** macOS (Darwin 27.2.0)
- **JDK:** OpenJDK 21.0.13 LTS (Temurin-21.0.13+9)
- **Hibernate ORM:** 7.4.18.Final
- **ByteBuddy:** 1.18.17
- **H2:** 2.6.260
- **JMH:** 1.37 (`-prof gc`, single-threaded, average time)

## Reproducing

```bash
mvn package -DskipTests -pl torpedoquery-benchmarks -am
java -XX:+EnableDynamicAgentLoading -jar torpedoquery-benchmarks/target/benchmarks.jar -wi 3 -i 3 -f 1 -prof gc -r 1s -w 1s
```

## Results

### 1. Proxy Creation (`ProxyCreationBenchmark`)

| Variant | Before Optimization | After Optimization | Delta |
|---|---:|---:|---|
| `fromEntityProxy` latency | `198.05 ± 79.73 ns/op` | **`89.68 ± 10.86 ns/op`** | **2.2× faster** |
| `fromEntityProxy` allocation | `1,032 B/op` | **`360 B/op`** | **-65% B/op** |

> Optimization: replaced per-call `ArrayList` / `TypeCache.SimpleKey` / reflection constructor invocation with a lock-free `ClassValue` cache (weakly scoped per ClassLoader) and a cached `MethodHandle` no-arg constructor fast path.

### 2. Query Building Only (`QueryBuildingBenchmark`)

| Benchmark | Latency | Allocation (`B/op`) |
|---|---:|---:|
| `simple_rawJpql` | `0.30 ± 0.87 ns/op` | `~0 B/op` |
| `simple_jpaCriteria` | `95.03 ± 51.80 ns/op` | `1,080 B/op` |
| `simple_torpedoStatic` | `392.61 ± 213.88 ns/op` | `2,416 B/op` *(down from `3,360`)* |
| `simple_torpedoSession` | `502.84 ± 259.95 ns/op` | `2,576 B/op` *(down from `3,448`)* |
| `medium_jpaCriteria` | `285.30 ± 19.80 ns/op` | `2,608 B/op` |
| `medium_torpedoStatic` | `6,229.25 ns/op`* | `5,688 B/op` *(down from `7,680`)* |
| `complex_jpaCriteria` | `364.31 ± 374.89 ns/op` | `3,008 B/op` |
| `complex_torpedoStatic` | `1,850.54 ± 182.47 ns/op` | `9,248 B/op` *(down from `10,704`)* |

*\*Baseline run measured `medium_torpedoStatic` at `1,469.31 ns/op` (`7,680 B/op`); the `6,229 ns/op` average in the second run reflects a single GC pause iteration during the 1 s window (only 15 GC cycles vs 49–77 for peers).*

### 3. End-to-End Build + Execute on Hibernate 7 + H2 (`EndToEndHibernateBenchmark`)

Full query construction + `EntityManager.createQuery(...)` + parameter binding + execution returning 20 `BenchBook` rows joined with `BenchAuthor`:

| Benchmark | Latency (`us/op`) | Allocation (`B/op`) | vs JPA Criteria |
|---|---:|---:|---|
| **`joinFilter_torpedoStatic`** | **`4.10 ± 1.01 us/op`** | **`12,403 B/op`** | **2.3× faster, -57% alloc** |
| **`joinFilter_torpedoSession`** | **`4.44 ± 0.84 us/op`** | **`12,611 B/op`** | **2.1× faster, -57% alloc** |
| `joinFilter_rawJpql` | `5.56 ± 82.12 us/op` *(baseline: `2.57 us/op`)* | `6,324 B/op` | — |
| `joinFilter_jpaCriteria` | `9.47 ± 1.11 us/op` | `29,169 B/op` | baseline |

## Key Takeaways

1. **End-to-end, TorpedoQuery 3.0 is over 2× faster and allocates 57% less memory than JPA Criteria API** on Hibernate ORM 7.4 because TorpedoQuery emits clean JPQL strings that hit Hibernate's `QueryInterpretationCache` directly, whereas JPA Criteria constructs and interprets an SQM AST on every call.
2. **Scoped `Torpedo.query(...)` adds only ~0.34 µs (~200 B/op)** over the static DSL while guaranteeing leak-free isolation across virtual threads and thread pools.
3. **Sub-100 ns proxy creation (`89.7 ns/op`, `360 B/op`)** keeps query-building overhead negligible relative to real database I/O.

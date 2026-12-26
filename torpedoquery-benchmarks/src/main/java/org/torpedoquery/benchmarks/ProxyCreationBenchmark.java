package org.torpedoquery.benchmarks;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.torpedoquery.benchmarks.BenchmarkEntities.BenchBook;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.internal.TorpedoMagic;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
public class ProxyCreationBenchmark {

    @TearDown
    public void tearDown() {
        TorpedoMagic.clear();
    }

    @Benchmark
    public BenchBook fromEntityProxy() {
        BenchBook proxy = Torpedo.from(BenchBook.class);
        TorpedoMagic.clear();
        return proxy;
    }
}

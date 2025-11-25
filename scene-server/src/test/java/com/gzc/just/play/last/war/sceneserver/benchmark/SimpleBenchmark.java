package com.gzc.just.play.last.war.sceneserver.benchmark;

import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 简单性能基准测试
 * 
 * 这是一个示例基准测试，演示JMH的使用方式
 * 
 * 运行方式:
 * mvn clean test -Dtest=SimpleBenchmark
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@State(Scope.Thread)
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 1)
public class SimpleBenchmark {
    
    private List<Integer> list;
    private static final int SIZE = 1000;
    
    @Setup(Level.Trial)
    public void setup() {
        list = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            list.add(i);
        }
    }
    
    @Benchmark
    public void benchmarkArrayListIteration(Blackhole bh) {
        int sum = 0;
        for (int i : list) {
            sum += i;
        }
        bh.consume(sum);
    }
    
    @Benchmark
    public void benchmarkArrayListStreamSum(Blackhole bh) {
        int sum = list.stream().mapToInt(Integer::intValue).sum();
        bh.consume(sum);
    }
    
    @Benchmark
    public void benchmarkSimpleArithmetic(Blackhole bh) {
        long result = 0;
        for (int i = 0; i < 1000; i++) {
            result += i * i;
        }
        bh.consume(result);
    }
    
    @Benchmark
    public void benchmarkStringConcatenation(Blackhole bh) {
        String result = "";
        for (int i = 0; i < 100; i++) {
            result += "value_" + i;
        }
        bh.consume(result);
    }
    
    @Benchmark
    public void benchmarkStringBuilder(Blackhole bh) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            sb.append("value_").append(i);
        }
        bh.consume(sb.toString());
    }
    
    public static void main(String[] args) throws RunnerException {
        Options opt = new OptionsBuilder()
                .include(SimpleBenchmark.class.getSimpleName())
                .forks(1)
                .build();
        new Runner(opt).run();
    }
}

# Phase 4.2 快速参考卡片

## 🎯 6个基准测试一览表

| # | 基准测试 | 目标 | 指标 | 优先级 | 文件 |
|----|---------|------|------|--------|------|
| 1 | **DamageCalculator** | 10K ops/sec | <100μs | 🔴 | `DamageCalculatorBenchmark.java` |
| 2 | **AttributeCalculator** | 5K ops/sec | <200μs | 🔴 | `AttributeCalculatorBenchmark.java` |
| 3 | **SkillExecution** | 1K ops/sec | <1ms | 🟡 | `SkillExecutionBenchmark.java` |
| 4 | **AIDecision** | 500 ops/sec | <2ms | 🟡 | `AIDecisionBenchmark.java` |
| 5 | **MessageBroadcaster** | 50K ops/sec | <20μs | 🔴 | `MessageBroadcasterBenchmark.java` |
| 6 | **Concurrency** | 1000+ 玩家 | <80% CPU | 🔴 | `ConcurrencyBenchmark.java` |

---

## 📍 文件位置速查

```
java_last-war/
├── scene-server/src/test/java/.../benchmark/
│   ├── DamageCalculatorBenchmark.java       ← 伤害计算
│   ├── AttributeCalculatorBenchmark.java    ← 属性计算
│   ├── SkillExecutionBenchmark.java         ← 技能执行
│   ├── AIDecisionBenchmark.java             ← AI决策
│   ├── MessageBroadcasterBenchmark.java     ← 消息广播
│   └── ConcurrencyBenchmark.java            ← 并发性能
│
├── doc/cppToJava/phase4/4.2/
│   ├── PHASE42_LAUNCH_SUMMARY.md            ← 启动总结 (本阶段)
│   ├── BENCHMARK_EXECUTION_GUIDE.md         ← 执行指南
│   └── QUICK_REFERENCE.md                   ← 本文件
```

---

## ⚡ 最常用命令

### 快速编译
```bash
mvn clean package -DskipTests
```

### 运行单个测试
```bash
# 伤害计算
mvn clean test -Dtest=DamageCalculatorBenchmark

# 属性计算
mvn clean test -Dtest=AttributeCalculatorBenchmark

# 技能执行
mvn clean test -Dtest=SkillExecutionBenchmark

# AI决策
mvn clean test -Dtest=AIDecisionBenchmark

# 消息广播
mvn clean test -Dtest=MessageBroadcasterBenchmark

# 并发性能
mvn clean test -Dtest=ConcurrencyBenchmark
```

### 运行所有基准测试
```bash
# 方式1: 循环运行
for test in DamageCalculatorBenchmark AttributeCalculatorBenchmark \
            SkillExecutionBenchmark AIDecisionBenchmark \
            MessageBroadcasterBenchmark ConcurrencyBenchmark; do
    mvn clean test -Dtest=$test
    echo "✓ $test 完成"
done

# 方式2: 重定向到日志
mvn clean test -Dtest=*Benchmark 2>&1 | tee benchmark-full.log
```

### 查看结果
```bash
# 查看 JSON 结果
cat scene-server/target/*benchmark-results.json | jq .

# 提取关键数据
jq '.[] | {test: .benchmark, score: .primaryMetric.score}' scene-server/target/*benchmark-results.json

# 生成简单报告
grep -E "Benchmark|score|ops/sec" benchmark-full.log
```

---

## 📊 性能指标解读

### 理想结果示例

```
DamageCalculatorBenchmark.benchmarkBasicDamageCalculation:
  Result "com.gzc.just.play.last.war...benchmark.DamageCalculatorBenchmark.benchmarkBasicDamageCalculation":
    10500.123 ops/sec
    (99.9% within 100 ms, 99% within 50 ms)

↓ 翻译：
- 吞吐量: 10,500 operations/sec ✓ (目标: 10,000)
- 99.9% 延迟: < 100ms ✓
- 99% 延迟: < 50ms ✓
```

### 警告信号

```
| 现象 | 原因 | 解决方案 |
|-----|------|---------|
| score < 目标 50% | 代码效率低/算法差 | 需要优化 |
| error > 20% | 结果波动大/干扰多 | 增加 warmup/iterations |
| GC pause > 100ms | 内存压力大/对象多 | 内存优化/对象池 |
| CPU > 80% | 热点频繁 | 缓存优化/并发调优 |
```

---

## 🔄 优化流程速记

### 第1步: 基线建立 (Day 1-2)
```
1. 编译项目
   mvn clean package -DskipTests

2. 运行所有基准
   (运行上面的循环命令)

3. 记录结果
   保存所有 *benchmark-results.json 文件
```

### 第2步: 瓶颈识别 (Day 3-4)
```
对比每个测试:
- score vs 目标值
- 如果 score < 目标值 * 0.8 → 需要优化
- 如果 score > 目标值 * 1.2 → 性能良好

优先级排序:
- 低于目标最多的 → P1
- 低于目标中等的 → P2
- 接近或超过目标 → P3
```

### 第3步: 优化实施 (Day 5+)
```
对于每个需要优化的项:
1. 分析代码
2. 应用优化策略
3. 重新编译
4. 运行基准测试
5. 对比性能提升
6. 记录结果
```

### 第4步: 验证与报告 (Week 4)
```
生成对比报告:
before.json vs after.json

计算性能提升:
improvement = (after - before) / before * 100%

验证达成情况:
所有测试是否都达成目标值?
```

---

## 🛠️ 优化建议速查

### 伤害计算 (10K → ?)
```
如果慢于目标:
□ 缓存属性查询结果
□ 简化/优化计算公式
□ 使用 int 替代 float (如可能)
□ 预计算常用值
```

### 属性计算 (5K → ?)
```
如果慢于目标:
□ 实施属性值缓存
□ 延迟计算非关键属性
□ 批量更新优化
□ 减少依赖计算
```

### 消息广播 (50K → ?)
```
如果慢于目标:
□ 对象池化 (避免频繁 new)
□ 消息批处理
□ 优先级队列优化
□ 消息压缩
```

### AI决策 (500 → ?)
```
如果慢于目标:
□ 缓存决策树节点结果
□ 每帧一次决策 (不是每次询问)
□ 寻路算法优化
□ 状态机简化
```

### 并发性能
```
如果 GC 暂停过长:
□ GC 参数调优 (-XX:+UseG1GC)
□ 对象池化减少 GC 压力
□ 堆内存调优

如果 CPU > 80%:
□ 减少锁竞争
□ 异步化处理
□ 缓存热数据
```

---

## 🧪 调试技巧

### 查看 GC 日志
```bash
# 添加 JVM 参数运行
mvn clean test -Dtest=ConcurrencyBenchmark \
  -DjvmArgs="-Xmx2g -Xms2g -XX:+PrintGCDetails -XX:+PrintGCTimeStamps"

# 查看 GC 日志
cat gc.log | grep -E "Full GC|Young GC|pause"
```

### 使用 Java Flight Recorder
```bash
# 运行带 JFR 的基准测试
java -XX:StartFlightRecording=filename=benchmark.jfr,settings=profile \
     -jar target/benchmarks.jar DamageCalculatorBenchmark

# 用 JDK Mission Control 打开 benchmark.jfr
```

### 检查热点方法
```bash
# 使用 async-profiler
./profiler.sh -d 30 -f flamegraph.html jps | grep benchmark

# 查看火焰图
open flamegraph.html
```

---

## 📈 预期结果范围

根据经验，以下是可能的基准测试结果范围：

### 伤害计算
```
未优化: 3,000 - 7,000 ops/sec
优化后: 8,000 - 15,000 ops/sec
目标:   10,000 ops/sec
```

### 消息广播
```
未优化: 20,000 - 40,000 ops/sec
优化后: 40,000 - 80,000 ops/sec
目标:   50,000 ops/sec
```

### 并发支持
```
目标:   1,000+ concurrent players
指标:   无内存泄漏，GC pause < 100ms
```

---

## ✅ 检查清单

运行前检查:
```
□ Java 版本 ≥ 21 (java -version)
□ Maven 版本 ≥ 3.8 (mvn -version)
□ 磁盘空间 > 5GB
□ RAM > 4GB 可用
□ 网络连接正常 (下载依赖)
```

运行中监控:
```
□ 编译成功无错误
□ 基准测试顺利启动
□ 没有异常堆栈跟踪
□ 结果文件正确生成
```

结果验证:
```
□ JSON 文件有效 (jq 能解析)
□ score 值合理 (> 0)
□ error 值正常 (< 目标值 50%)
□ 所有 6 个测试都完成
```

---

## 📞 快速故障排查

### 编译失败
```
错误: 找不到符号 DamageCalculator
→ 检查 common 模块是否编译成功
→ 运行 mvn clean package -DskipTests

错误: JMH 注解处理器错误
→ 清理 target 目录
→ 检查 JMH 依赖版本
```

### 运行失败
```
错误: 测试类不存在
→ 检查文件路径是否正确
→ 确保编译成功后再运行

错误: 性能指标为 0 或异常
→ 检查 Blackhole 使用是否正确
→ 检查 setup() 方法是否执行
```

### 结果异常
```
score 波动很大 (>20%)
→ 增加 warmup 和 measurement 次数
→ 关闭其他应用
→ 禁用 CPU 睡眠

score 全为 0 或负数
→ 检查基准测试方法实现
→ 确保返回有效的结果
```

---

## 🚀 一键执行脚本

```bash
#!/bin/bash
# run-benchmarks.sh

echo "=== Last War 性能基准测试 ==="
echo "开始时间: $(date)"
echo ""

# 编译
echo "📦 编译项目..."
mvn clean package -DskipTests || exit 1

# 运行基准
echo ""
echo "🏃 运行基准测试..."

tests=(
    "DamageCalculatorBenchmark"
    "AttributeCalculatorBenchmark"
    "SkillExecutionBenchmark"
    "AIDecisionBenchmark"
    "MessageBroadcasterBenchmark"
    "ConcurrencyBenchmark"
)

for test in "${tests[@]}"; do
    echo ""
    echo "运行: $test"
    mvn clean test -Dtest="$test" || continue
    echo "✓ $test 完成"
done

echo ""
echo "📊 生成性能报告..."
mkdir -p benchmark-results
cp target/*benchmark-results.json benchmark-results/ 2>/dev/null

echo ""
echo "✅ 完成！时间: $(date)"
echo "📁 结果保存在: ./benchmark-results/"
```

使用:
```bash
chmod +x run-benchmarks.sh
./run-benchmarks.sh
```

---

## 📖 更多信息

- 详细指南: `BENCHMARK_EXECUTION_GUIDE.md`
- 启动总结: `PHASE42_LAUNCH_SUMMARY.md`
- Phase 4 计划: `../PHASE4_DETAILED_PLAN.md`

---

**版本**: 1.0  
**更新时间**: 2025-11-25  
**维护者**: AI 编程助手  

🎯 **现在就开始性能优化之旅吧！**

# Phase 4.1 单元测试快速启动指南

**日期**: 2025-11-22  
**内容**: 如何运行和验证已编写的单元测试

---

## 🚀 快速开始（5 分钟）

### 第 1 步：验证 Maven 安装
```bash
mvn -version
```

**期望输出**:
```
Apache Maven 3.8.x
Java version: 11+ (或更高)
```

### 第 2 步：编译项目
```bash
cd c:\lastWar\Server_2015021\java_last-war
mvn clean compile
```

### 第 3 步：运行所有测试
```bash
mvn test
```

**期望输出**:
```
Tests run: 59, Failures: 0, Errors: 0, Skipped: 0
```

---

## 📋 详细命令

### 运行所有测试
```bash
# 完整清理和测试
mvn clean test

# 仅运行测试（不清理）
mvn test

# 跳过测试
mvn clean package -DskipTests
```

### 运行特定模块的测试

#### Scene Server 测试
```bash
mvn -pl scene-server test
```

输出应显示：
```
GameUnitTest ................ [29 tests]
DamageCalculatorTest ........ [15 tests]
HeroAttributeTest ........... [15 tests]
```

#### Central Server 测试
```bash
mvn -pl central-server test
```

输出应显示：
```
AchievementManagerTest ...... [14 tests]
```

### 运行特定测试类

#### 运行 GameUnit 测试
```bash
mvn -pl scene-server test -Dtest=GameUnitTest
```

#### 运行伤害计算测试
```bash
mvn -pl scene-server test -Dtest=DamageCalculatorTest
```

#### 运行属性系统测试
```bash
mvn -pl scene-server test -Dtest=HeroAttributeTest
```

#### 运行成就系统测试
```bash
mvn -pl central-server test -Dtest=AchievementManagerTest
```

### 运行特定测试方法

```bash
# 仅运行生命值测试
mvn -pl scene-server test -Dtest=GameUnitTest#testHealthManagement

# 仅运行伤害计算测试
mvn -pl scene-server test -Dtest=DamageCalculatorTest#testBaseDamageCalculation
```

---

## 📊 生成覆盖率报告

### 方法 1：使用 JaCoCo Maven 插件

```bash
# Central Server 覆盖率报告（已配置）
mvn -pl central-server clean test jacoco:report

# 生成的报告位置
central-server/target/site/jacoco/index.html
```

### 方法 2：查看覆盖率汇总

```bash
# 生成所有模块的覆盖率报告
mvn clean verify

# 或手动在 central-server 中：
cd central-server
mvn test jacoco:report
```

### 打开报告（在浏览器中）
```
central-server/target/site/jacoco/index.html
```

---

## ✅ 验证测试通过

### 完整输出示例

```
-------------------------------------------------------
 T E S T S
-------------------------------------------------------
Running com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitTest
测试GameUnit初始化 .................................. PASSED
测试生命值管理 .................................... PASSED
测试伤害承受 ...................................... PASSED
... 更多测试 ...

Running com.gzc.just.play.last.war.sceneserver.damage.DamageCalculatorTest
测试基础伤害计算 .................................. PASSED
测试防御力减伤 .................................... PASSED
... 更多测试 ...

Results:
Tests run: 59
Failures: 0
Errors: 0
Skipped: 0
Time elapsed: XX seconds

BUILD SUCCESS
```

---

## 🐛 常见问题和解决方案

### 问题 1：找不到测试类
```
ERROR: Could not find definition for tests: GameUnitTest
```

**解决方案**:
```bash
# 确保在项目根目录
cd c:\lastWar\Server_2015021\java_last-war

# 清理并重新编译
mvn clean compile

# 再次运行测试
mvn test
```

### 问题 2：编译错误
```
ERROR: Compilation failure
```

**可能原因**:
- JDK 版本不匹配（需要 11+）
- 缺少依赖

**解决方案**:
```bash
# 检查 Java 版本
java -version

# 重新下载依赖
mvn clean dependency:resolve

# 重新编译
mvn clean compile
```

### 问题 3：测试失败
```
Tests run: 59, Failures: 1, Errors: 0, Skipped: 0
```

**解决方案**:
```bash
# 查看详细输出
mvn test -X

# 或使用 IDE 调试运行单个测试
```

### 问题 4：测试超时
```
Timeout: Test execution timed out
```

**解决方案**:
```bash
# 增加超时时间
mvn test -DargLine=-Xmx1024m

# 或修改 surefire 插件配置
```

---

## 📁 测试文件位置

### Scene Server 测试
```
scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/
├── gameobject/
│   └── unit/
│       └── GameUnitTest.java
├── damage/
│   └── DamageCalculatorTest.java
└── attribute/
    └── HeroAttributeTest.java
```

### Central Server 测试
```
central-server/src/test/java/com/gzc/just/play/last/war/centralserver/
└── achievement/
    └── AchievementManagerTest.java
```

---

## 🎯 测试覆盖的模块

| 模块 | 测试类 | 用例数 | 覆盖范围 |
|------|--------|--------|---------|
| 游戏对象 | GameUnitTest | 15 | 生命值、伤害、死亡、复活 |
| 伤害系统 | DamageCalculatorTest | 15 | 伤害计算、防御、暴击、治疗 |
| 属性系统 | HeroAttributeTest | 15 | 属性修饰符、缓存、边界值 |
| 成就系统 | AchievementManagerTest | 14 | 进度、完成、奖励、类型 |
| **合计** | **4 个** | **59 个** | **基础系统** |

---

## 📈 预期测试结果

### 测试摘要
```
Tests run:        59
Passed:           59 (100%)
Failed:           0
Skipped:          0
Errors:           0

Build Status:     SUCCESS ✅
```

### 模块分布
```
GameUnitTest:              15/15 ✅
DamageCalculatorTest:      15/15 ✅
HeroAttributeTest:         15/15 ✅
AchievementManagerTest:    14/14 ✅
────────────────────────
总计:                     59/59 ✅
```

---

## 💡 进阶用法

### 并行运行测试（加快速度）
```bash
mvn test -DparallelThreads=4
```

### 生成 Surefire 报告
```bash
mvn surefire-report:report
# 报告位置: target/site/surefire-report.html
```

### 查看测试覆盖的代码行数
```bash
# 在 central-server 中
mvn clean test jacoco:report

# 查看报告
open central-server/target/site/jacoco/index.html
```

### 运行特定包的测试
```bash
# 仅运行 sceneserver 包的测试
mvn -pl scene-server test -Dtest="com.gzc.just.play.last.war.sceneserver.**"
```

---

## 🔍 验证测试质量

### 检查测试代码风格
```bash
# 使用 Maven 的代码检查插件
mvn checkstyle:check
```

### 运行静态分析
```bash
# 需要配置 SpotBugs 或 PMD
mvn spotbugs:check
```

---

## 📚 相关命令速查

| 命令 | 说明 |
|------|------|
| `mvn test` | 运行所有测试 |
| `mvn clean test` | 清理后运行所有测试 |
| `mvn -pl scene-server test` | 仅运行 scene-server 测试 |
| `mvn test -Dtest=GameUnitTest` | 运行特定测试类 |
| `mvn test -Dtest=GameUnitTest#testHealthManagement` | 运行特定测试方法 |
| `mvn jacoco:report` | 生成覆盖率报告 |
| `mvn surefire-report:report` | 生成测试报告 |
| `mvn clean test -X` | 运行测试（详细输出） |

---

## 🎬 下一步

### 阶段完成后
1. ✅ 所有 59 个测试通过
2. ✅ 代码覆盖率报告生成
3. ⏳ 增加更多测试用例
4. ⏳ 进入性能优化阶段

### 编写更多测试
```bash
# 查看 PHASE4_IMPLEMENTATION_CHECKLIST.md
# 了解待编写的测试用例

# 逐步添加其他系统的测试
# 如：技能、效果、视野、移动等
```

---

## 📞 故障排查

### 测试不运行
```bash
# 确保测试文件在正确位置
# src/test/java/...

# 确保类名以 Test 结尾
# 或使用 @Test 注解

# 重新编译
mvn clean compile
```

### 依赖问题
```bash
# 更新依赖
mvn dependency:tree

# 清理本地仓库
mvn clean dependency:purge-local-repository
```

### 性能问题
```bash
# 使用更少的并发线程
mvn test -DparallelThreads=1

# 增加内存
mvn -Xmx1024m test
```

---

## ✨ 成功标志

当看到以下输出时，表示测试框架正常工作：

```
[INFO] -------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] -------------------------------------------------------
[INFO] Total time: XX seconds
[INFO] Finished at: 2025-11-22T...
[INFO] -------------------------------------------------------
```

---

**快速启动指南完成！** 🚀

现在您已经可以运行 Phase 4.1 的单元测试了。

下一步：运行 `mvn test` 并查看所有 59 个测试通过！

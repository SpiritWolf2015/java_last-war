# Phase 4 快速启动指南

**版本**: 1.0  
**日期**: 2025-11-22  
**项目**: Last War Java 服务器移植 - Phase 4  
**状态**: 计划阶段

---

## 🚀 Phase 4 是什么？

Phase 4 是 Last War 服务器代码迁移的**强化与集成阶段**，包括三个核心工作：

1. **单元测试框架** - 为 Phase 3 的 8,320+ 行代码编写 60+ 个测试用例
2. **性能优化** - 通过基准测试识别瓶颈并优化关键路径
3. **数据库持久化** - 将所有游戏状态持久化到 MySQL + Redis 缓存

---

## 📋 Phase 4 阶段概览

### 阶段 4.1：单元测试框架 (1-2周)
**目标**: 编写 60+ 个测试用例，达到 60% 覆盖率

**主要任务**:
```
1. 配置 JUnit 5 + Mockito + AssertJ
2. 创建测试目录结构
3. 编写核心模块测试用例
4. 集成 CI/CD 测试流程
```

**涉及模块**:
- 游戏对象系统 (6个测试类)
- 伤害计算系统 (4个测试类)
- 属性系统 (3个测试类)
- 技能系统 (3个测试类)
- 效果系统 (3个测试类)
- 视野移动系统 (4个测试类)
- 社交系统 (3个测试类)
- AI系统 (4个测试类)

**新增代码量**: 4,500+ 行测试代码

---

### 阶段 4.2：性能优化 (2-3周)
**目标**: 识别瓶颈并优化关键路径，提升性能 20%+

**性能基准目标**:
| 场景 | 目标 | 指标 |
|-----|------|------|
| 伤害计算 | 10,000 calc/sec | < 100μs |
| 属性计算 | 5,000 calc/sec | < 200μs |
| 技能执行 | 1,000 exec/sec | < 1ms |
| AI 决策 | 500 decision/sec | < 2ms |
| 消息广播 | 50,000 msg/sec | < 20μs |
| 并发玩家 | 1,000+ players | 无泄漏 |

**优化方向**:
- 缓存属性计算结果
- 批量处理消息
- 对象池化
- 决策树缓冲
- 内存优化

**新增代码量**: 1,200+ 行基准测试代码

---

### 阶段 4.3：数据库持久化 (3-4周)
**目标**: 完整的游戏状态数据库存储和缓存

**核心表设计**:
```
players (玩家表)
player_attributes (属性表)
player_inventory (物品表)
player_achievements (成就表)
teams (队伍表)
team_members (成员表)
battles (战斗表)
battle_records (战斗记录表)
leaderboard (排行榜表)
npcs (NPC表)
```

**技术栈**:
- ORM: JPA/Hibernate 或 MyBatis
- 数据库: MySQL
- 缓存: Redis
- 连接池: HikariCP

**新增代码量**: 5,000+ 行 (实体 + Repository + Service)

---

## 🛠️ 快速部署步骤

### Step 1: 环境准备 (30 分钟)

**检查 Java 环境**:
```bash
java -version          # 需要 JDK 11+
javac -version
```

**检查依赖管理工具**:
```bash
gradle -v              # 或 mvn -v
```

---

### Step 2: Phase 4.1 - 单元测试框架 (1周)

**2.1 添加测试依赖** (build.gradle 或 pom.xml)
```gradle
testImplementation 'org.junit.jupiter:junit-jupiter:5.9.0'
testImplementation 'org.mockito:mockito-core:5.0.0'
testImplementation 'org.mockito:mockito-junit-jupiter:5.0.0'
testImplementation 'org.assertj:assertj-core:3.23.0'
```

**2.2 创建测试目录结构**
```
mkdir -p src/test/java/com/gzc/just/play/last/war/sceneserver/game
mkdir -p src/test/java/com/gzc/just/play/last/war/sceneserver/damage
mkdir -p src/test/java/com/gzc/just/play/last/war/sceneserver/skill
mkdir -p src/test/java/com/gzc/just/play/last/war/centralserver/achievement
mkdir -p src/test/java/com/gzc/just/play/last/war/centralserver/team
```

**2.3 编写第一个测试类** (示例)
```java
// src/test/java/.../game/GameUnitTest.java
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;

public class GameUnitTest {
    
    @Test
    public void testHPManagement() {
        GameUnit unit = new GameUnit(100);
        unit.takeDamage(30);
        
        assertThat(unit.getCurrentHP()).isEqualTo(70);
    }
    
    @Test
    public void testDeathHandling() {
        GameUnit unit = new GameUnit(100);
        unit.takeDamage(100);
        
        assertThat(unit.isAlive()).isFalse();
    }
}
```

**2.4 运行测试**
```bash
gradle test                    # 运行所有测试
gradle test --tests GameUnitTest  # 运行特定测试类
```

**2.5 查看测试覆盖率**
```bash
gradle test jacocoTestReport   # 需先配置 Jacoco
# 查看报告: build/reports/jacoco/test/html/index.html
```

---

### Step 3: Phase 4.2 - 性能优化 (2周)

**3.1 添加 JMH 依赖**
```gradle
compileOnly 'org.openjdk.jmh:jmh-core:1.35'
annotationProcessor 'org.openjdk.jmh:jmh-generator-annprocess:1.35'
```

**3.2 编写基准测试**
```java
// src/jmh/java/DamageCalculatorBenchmark.java
import org.openjdk.jmh.annotations.*;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
public class DamageCalculatorBenchmark {
    
    @Benchmark
    public DamageResult benchmarkCalculateDamage() {
        GameUnit attacker = new GameUnit(100);
        GameUnit defender = new GameUnit(100);
        return DamageCalculator.calculateDamage(attacker, defender);
    }
}
```

**3.3 运行基准测试**
```bash
gradle jmh
```

**3.4 分析性能报告**
```
查看: build/results/jmh/results.json
```

---

### Step 4: Phase 4.3 - 数据库集成 (2周)

**4.1 添加数据库依赖** (build.gradle)
```gradle
implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
implementation 'mysql:mysql-connector-java:8.0.31'
implementation 'org.springframework.boot:spring-boot-starter-data-redis'
```

**4.2 配置数据库连接** (application.yml)
```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/last_war?useSSL=false&characterEncoding=utf8
    username: root
    password: root
    driver-class-name: com.mysql.cj.jdbc.Driver
  
  jpa:
    hibernate:
      ddl-auto: update
    show-sql: false
    properties:
      hibernate.dialect: org.hibernate.dialect.MySQL8Dialect
  
  redis:
    host: localhost
    port: 6379
    password: 
    database: 0
```

**4.3 创建实体类** (示例)
```java
@Entity
@Table(name = "players")
public class PlayerEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long playerId;
    
    private String name;
    private int level;
    private long experience;
    
    // getter/setter
}
```

**4.4 创建 Repository**
```java
@Repository
public interface PlayerRepository extends JpaRepository<PlayerEntity, Long> {
    Optional<PlayerEntity> findByName(String name);
    List<PlayerEntity> findByLevelGreaterThan(int level);
}
```

**4.5 创建 Service**
```java
@Service
@Transactional
public class PlayerPersistenceService {
    
    @Autowired
    private PlayerRepository playerRepository;
    
    @Cacheable(value = "players", key = "#playerId")
    public PlayerEntity getPlayer(Long playerId) {
        return playerRepository.findById(playerId)
            .orElseThrow(() -> new PlayerNotFoundException(playerId));
    }
    
    @CacheEvict(value = "players", key = "#player.playerId")
    public void savePlayer(PlayerEntity player) {
        playerRepository.save(player);
    }
}
```

**4.6 运行数据库迁移**
```bash
gradle flyway:migrate         # 使用 Flyway（可选）
```

---

## 📊 Phase 4 执行时间表

```
Week 1: 单元测试框架建设
├─ Day 1-2: JUnit 5 + Mockito 配置
├─ Day 3-4: 编写核心模块测试
└─ Day 5:   测试覆盖率分析

Week 2: 性能优化
├─ Day 1-2: JMH 基准测试
├─ Day 3-4: 性能瓶颈优化
└─ Day 5:   性能对比报告

Week 3: 数据库设计与初始化
├─ Day 1-2: 数据库设计 + SQL
├─ Day 3-4: 实体类 + Repository
└─ Day 5:   缓存层配置

Week 4: 数据库服务与集成
├─ Day 1-2: Persistence Service 实现
├─ Day 3-4: 业务模块集成
└─ Day 5:   完整集成测试
```

---

## ✅ Phase 4 交付清单

### 代码交付物
- [ ] 60+ 个单元测试用例 (4,500+ 行代码)
- [ ] 8 个 JMH 基准测试 (1,200+ 行代码)
- [ ] 15 个实体类 (实体定义)
- [ ] 15 个 Repository 类 (数据访问)
- [ ] 12 个 Service 类 (业务逻辑, 5,000+ 行)
- [ ] 数据库设计文档和 SQL 脚本

### 文档交付物
- [ ] PHASE4_DETAILED_PLAN.md (此文档)
- [ ] PHASE4_QUICK_START.md (快速启动)
- [ ] PHASE4_TEST_COVERAGE_REPORT.md
- [ ] PHASE4_PERFORMANCE_REPORT.md
- [ ] PHASE4_DATABASE_SCHEMA.md
- [ ] PHASE4_IMPLEMENTATION_PROGRESS.md

### 质量指标
- [ ] 单元测试覆盖率: ≥ 60%
- [ ] 所有测试通过率: 100%
- [ ] 代码质量评分: ≥ 90/100
- [ ] 性能提升: ≥ 20%
- [ ] 数据库集成完成度: 100%

---

## 🎯 核心成功因素

1. **测试优先** - 为每个功能编写测试
2. **性能意识** - 持续监控性能指标
3. **数据驱动** - 所有决策基于数据分析
4. **团队协作** - 每日进度同步

---

## 📞 常见问题

**Q: Phase 4 需要多久完成？**  
A: 4 周（全职团队 2-3 人）。可并行进行以加快进度。

**Q: Phase 4 需要哪些工具？**  
A: JUnit 5、Mockito、JMH、MySQL、Redis、Gradle/Maven

**Q: 能跳过某些阶段吗？**  
A: 不建议。单元测试为质量保证，性能优化是必需，数据库是项目上线的基础。

**Q: 如何处理遗留代码？**  
A: 优先为新代码编写测试，逐步为关键路径的遗留代码补充测试。

---

## 🚀 下一步行动

1. **确认计划** - 与团队确认 Phase 4 时间表
2. **环境准备** - 设置 JUnit、Mockito、JMH、MySQL、Redis
3. **任务分配** - 分配测试、性能、数据库任务给团队成员
4. **启动 4.1** - 开始单元测试框架建设

---

**计划制定者**: AI 编程助手  
**计划日期**: 2025-11-22  
**状态**: ✅ 待确认与执行  

📘 **完整详细计划请查看**: `PHASE4_DETAILED_PLAN.md`  
📊 **项目总体进度**: Phase 1-3 完成，Phase 4 计划已就绪！

🎮 **准备好开始 Phase 4 了吗？**

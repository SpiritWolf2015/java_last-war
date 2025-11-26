# Last War Java服务器性能优化指南

## 概述

本文档描述了Last War Java服务器的数据库性能优化策略和实施方案，作为Phase 4.3数据库持久化集成的一部分。

## 性能优化策略

### 1. 数据库层面优化

#### 1.1 索引优化

已为以下字段创建索引，提高查询性能：

- **players表**:
  - `idx_username`: 用户名索引，用于登录查询
  - `idx_level`: 等级索引，用于等级排行榜
  - `idx_create_time`: 创建时间索引，用于时间范围查询
  - `idx_players_online_status`: 复合索引（is_online, last_login_time），优化在线玩家查询

- **player_attributes表**:
  - `idx_player_id`: 玩家ID索引，用于属性查询
  - `idx_attribute_type`: 属性类型索引，用于按类型查询
  - `uk_player_attribute`: 唯一约束（player_id, attribute_type），防止重复属性

- **battles表**:
  - `idx_battle_type`: 战斗类型索引，用于按类型查询
  - `idx_status`: 状态索引，用于状态过滤
  - `idx_start_time`: 开始时间索引，用于时间范围查询

#### 1.2 查询优化

- **批量查询**: 使用`findByPlayerIdIn`等方法减少数据库往返
- **分页查询**: 大数据量查询使用分页，避免内存溢出
- **延迟加载**: 使用`@ManyToOne(fetch = FetchType.LAZY)`减少不必要的数据加载
- **批量更新**: 使用`@Modifying`注解的批量更新方法，减少SQL执行次数

#### 1.3 连接池优化

使用HikariCP连接池，配置如下：

```yaml
spring:
  datasource:
    hikari:
      connection-timeout: 30000      # 连接超时30秒
      idle-timeout: 600000          # 空闲超时10分钟
      max-lifetime: 1800000         # 连接最大生存时间30分钟
      maximum-pool-size: 20         # 最大连接数20
      minimum-idle: 10              # 最小空闲连接数10
      pool-name: SceneServerHikariCP # 连接池名称
```

### 2. 缓存层面优化

#### 2.1 Redis缓存策略

使用Redis作为二级缓存，缓存策略如下：

- **玩家数据**: 缓存5分钟，包含基本信息和属性
- **NPC数据**: 缓存10分钟，包括配置和实例
- **配置数据**: 缓存1小时，包括游戏配置
- **队伍数据**: 缓存5分钟，包括成员信息
- **成就数据**: 缓存30分钟，包括进度信息
- **战斗数据**: 缓存30分钟，仅进行中的战斗

#### 2.2 缓存键设计

采用分层的缓存键设计，便于管理和清理：

```
lastwar:player:{playerId}           # 玩家基础信息
lastwar:player_attr:{playerId}       # 玩家属性
lastwar:player_attr:{playerId}-{type} # 特定属性类型
lastwar:team:{teamId}                # 队伍信息
lastwar:battle:{battleId}            # 战斗信息
lastwar:leaderboard:{type}           # 排行榜信息
```

#### 2.3 缓存更新策略

- **写穿透**: 更新数据库时同步更新缓存
- **异步更新**: 非关键缓存使用异步更新
- **缓存失效**: 相关数据变更时主动清理缓存
- **定时刷新**: 排行榜等定期刷新

### 3. 应用层面优化

#### 3.1 线程池配置

配置多个线程池，隔离不同类型的任务：

```java
// 异步任务线程池
@Bean(name = "taskExecutor")
public Executor taskExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(10);
    executor.setMaxPoolSize(50);
    executor.setQueueCapacity(100);
    executor.setThreadNamePrefix("Async-");
    return executor;
}

// 数据库查询线程池
@Bean(name = "dbQueryExecutor")
public Executor dbQueryExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(5);
    executor.setMaxPoolSize(20);
    executor.setQueueCapacity(50);
    executor.setThreadNamePrefix("DB-Query-");
    return executor;
}
```

#### 3.2 JPA优化

- **批量插入**: 使用`saveAll`进行批量插入
- **批量更新**: 使用`@Modifying`注解的批量更新
- **延迟加载**: 关联实体使用`FetchType.LAZY`
- **查询优化**: 使用Specification进行复杂查询

#### 3.3 事务管理

- **只读事务**: 查询操作使用`@Transactional(readOnly = true)`
- **事务传播**: 合理设置事务传播级别
- **事务超时**: 设置合理的事务超时时间

## 性能监控

### 1. 数据库监控

- **连接池监控**: 监控连接池使用情况
- **慢查询监控**: 记录执行时间超过阈值的查询
- **数据库指标**: 监控QPS、TPS、响应时间等

### 2. 缓存监控

- **缓存命中率**: 监控缓存的命中率
- **缓存大小**: 监控缓存占用内存
- **缓存操作**: 监控缓存的读写操作

### 3. 应用监控

- **线程池监控**: 监控线程池使用情况
- **GC监控**: 监控垃圾回收情况
- **内存使用**: 监控JVM内存使用情况

## 性能指标

### 1. 数据库性能指标

- **查询响应时间**: 平均响应时间 < 100ms
- **批量操作响应时间**: 平均响应时间 < 500ms
- **连接池使用率**: 连接池使用率 < 80%
- **慢查询比例**: 慢查询比例 < 1%

### 2. 缓存性能指标

- **缓存命中率**: 缓存命中率 > 80%
- **缓存操作响应时间**: 平均响应时间 < 10ms
- **缓存大小**: 缓存占用内存 < 2GB

### 3. 应用性能指标

- **API响应时间**: 平均响应时间 < 200ms
- **并发用户数**: 支持1000+并发用户
- **CPU使用率**: CPU使用率 < 80%
- **GC暂停时间**: GC暂停时间 < 100ms

## 性能优化建议

### 1. 日常优化

- **定期分析慢查询**: 每周分析慢查询日志，优化SQL
- **监控缓存命中率**: 定期检查缓存命中率，调整缓存策略
- **检查连接池**: 监控连接池使用情况，调整连接池大小

### 2. 定期优化

- **数据库索引优化**: 每月分析索引使用情况，添加或删除索引
- **缓存策略调整**: 每季度评估缓存策略，调整缓存时间
- **代码性能分析**: 每季度进行性能分析，优化热点代码

### 3. 应急优化

- **性能问题定位**: 使用性能分析工具快速定位性能瓶颈
- **临时优化措施**: 实施临时优化措施缓解性能问题
- **长期优化方案**: 制定长期优化方案，彻底解决性能问题

## 性能测试

### 1. 压力测试

- **并发用户测试**: 模拟1000+并发用户
- **大数据量测试**: 测试100万+玩家数据的性能
- **长时间运行测试**: 测试系统长时间运行的稳定性

### 2. 性能基准测试

- **API响应时间基准**: 测试各API的响应时间
- **数据库查询基准**: 测试各查询的性能
- **缓存操作基准**: 测试缓存操作的性能

### 3. 性能回归测试

- **代码变更影响**: 测试代码变更对性能的影响
- **数据库变更影响**: 测试数据库结构变更对性能的影响
- **配置变更影响**: 测试配置变更对性能的影响

## 结论

通过上述优化策略，Last War Java服务器可以达到以下性能目标：

- 支持1000+并发用户
- 平均API响应时间 < 200ms
- 数据库查询响应时间 < 100ms
- 缓存命中率 > 80%
- 系统稳定性 > 99.9%

这些优化措施将显著提高系统的性能和稳定性，为用户提供更好的游戏体验。
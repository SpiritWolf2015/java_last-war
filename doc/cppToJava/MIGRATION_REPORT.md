# Share和GameServer模块迁移报告

## 迁移概述

本次迁移将`share`和`gameserver`模块的功能分散到现有的模块结构中，使代码组织更加清晰，符合与C++服务器架构的一致性。

## 迁移详情

### 1. Share模块迁移

**目标位置**: `share/` → `common/src/main/java/com/gzc/just/play/last/war/common/share/`

**迁移的功能模块**:
- `cache/` - 缓存管理相关
  - `CacheableRepository.java`
  - `CacheableRepositoryImpl.java`
  - `CacheConfig.java`
  - `CacheManager.java`

- `communication/` - 通信相关
  - `ErrorMessage.java`
  - `GameEvent.java`
  - `GameEventHandler.java`
  - `GameEventHandlerRegistry.java`
  - `MessageBus.java`
  - `MessageHandler.java`
  - `MessageHandlerRegistry.java`
  - `ResponseMessage.java`
  - `ServerMessage.java`

- `distributed/` - 分布式相关
  - `DistributedLock.java`
  - `LoadBalancer.java`
  - `ServerRegistry.java`

- `performance/` - 性能相关
  - `AsyncTaskExecutor.java`
  - `Monitored.java`
  - `PerformanceAspect.java`
  - `PerformanceMonitor.java`
  - `VirtualThreadManager.java`

- `persistence/` - 持久化相关
  - `BaseEntity.java`
  - `BaseRepository.java`
  - `BaseRepositoryImpl.java`
  - `DatabaseConfig.java`

### 2. GameServer模块迁移

#### 2.1 迁移到Common模块

**目标位置**: `gameserver/src/main/java/com/gzc/just/play/last/war/gameserver/message/` → `common/src/main/java/com/gzc/just/play/last/war/common/message/`

**迁移的功能**:
- 通用消息处理框架
  - `MessageDispatcher.java`
  - `MessageHandler.java`
  - 各种消息处理器类

#### 2.2 迁移到Central-Server模块

**目标位置**: `gameserver/` → `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/`

**迁移的功能**:
- `guild/` - 公会系统
  - `GuildManager.java`
  - `model/Guild.java`
  - `model/GuildMember.java`
  - `repository/GuildMemberRepository.java`
  - `repository/GuildRepository.java`

- `inventory/` - 背包/物品系统
  - `InventoryManager.java`
  - `model/Inventory.java`
  - `model/Item.java`
  - `model/ItemStack.java`
  - `repository/InventoryRepository.java`
  - `repository/ItemRepository.java`
  - `repository/ItemStackRepository.java`

- `quest/` - 任务系统
  - `QuestManager.java`

## 后续工作

### 1. 包名修复

需要修改迁移后的Java文件中的包名，以匹配新的位置：
- `com.gzc.just.play.last.war.share.*` → `com.gzc.just.play.last.war.common.share.*`
- `com.gzc.just.play.last.war.gameserver.*` → `com.gzc.just.play.last.war.centralserver.*` (对于业务逻辑)
- `com.gzc.just.play.last.war.gameserver.message.*` → `com.gzc.just.play.last.war.common.message.*` (对于通用消息处理)

### 2. 依赖更新

更新各模块的pom.xml文件，添加对新位置的依赖：
- central-server需要依赖common模块中的共享功能
- 其他服务器可能需要common模块中的消息处理功能

### 3. 删除旧模块

迁移完成后，可以删除以下空目录：
- `share/` 目录
- `gameserver/` 目录

### 4. 测试验证

验证迁移后的代码是否能正常编译和运行：
- 检查包导入是否正确
- 检查依赖关系是否正确
- 进行基本的编译测试

## 架构优势

迁移后的架构有以下优势：

1. **更清晰的职责分离**
   - common模块包含所有共享功能
   - 各服务器模块专注于自己的业务逻辑

2. **与C++架构的一致性**
   - central-server对应C++的CentralServer
   - 公会、背包、任务系统集中在central-server

3. **更好的可维护性**
   - 相关功能集中在一起
   - 减少了模块间的依赖

## 风险与注意事项

1. **包名修改可能导致编译错误**
   - 需要系统性地检查和修改所有导入语句

2. **依赖关系可能复杂化**
   - 需要仔细管理各模块间的依赖关系

3. **测试需要更新**
   - 需要更新测试代码中的导入和引用

## 建议的后续步骤

1. 执行包名批量替换脚本
2. 更新各模块的pom.xml文件
3. 进行编译测试并修复错误
4. 进行基本的功能测试
5. 删除空的share和gameserver目录

完成这些步骤后，项目结构将更加清晰，并且与C++架构保持一致。
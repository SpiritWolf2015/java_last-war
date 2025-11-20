# C++服务器缓存与数据库技术使用分析

## 概述
本文档分析了C++服务器项目中各子服务器模块对缓存技术和数据库(DB)技术的使用情况，包括存储逻辑流程、读写分离策略、数据持久化方式以及各模块存储的数据类型。

## 1. 数据库架构与组件

### 1.1 核心数据库组件

#### IDBConnector
- **位置**: `CommonCPlus/DBMgr.h/cpp`
- **功能**: MySQL数据库连接器，封装了基本的数据库操作
- **特点**:
  - 支持自动重连(MYSQL_OPT_RECONNECT)
  - 使用UTF-8字符集
  - 支持多语句执行(CLIENT_MULTI_STATEMENTS)
  - 提供多种数据类型获取方法(INT32, INT64, String等)

#### DBActiveWrapper
- **位置**: `CommonCPlus/DBActiveWrapper.h/cpp`
- **功能**: 数据库异步操作包装器，基于Active对象模式
- **特点**:
  - 使用异步消息机制处理数据库操作
  - 每个包装器有独立的工作线程
  - 支持Protocol Buffers消息序列化
  - 提供负载均衡机制(通过GetPendingWorkNum)

#### CCSDataSource
- **位置**: `CommonCPlus/CSDataSource.h/cpp`
- **功能**: 数据源管理，负责创建和管理数据库连接
- **特点**:
  - 封装IDBConnector的初始化
  - 管理数据库连接配置

### 1.2 数据库类型
系统使用两种主要数据库:
1. **游戏数据库(eDB_GameDb)**: 存储玩家核心数据
2. **CDK数据库(eDB_CdkeyDb)**: 存储礼品码和兑换信息

## 2. 缓存架构与Redis使用

### 2.1 Redis连接管理
CentralServer使用两个Redis连接:
- **用户数据缓存Redis**: `GetUserDBCacheRedisHandler()`
- **逻辑缓存Redis**: `GetLogicRedisHandler()`

### 2.2 缓存数据结构
- **用户缓存键格式**: `usercache:{GUID}`
- **CDK缓存键格式**: 
  - `cdk:{CDK字符串}` - 存储CDK对应的礼品ID
  - `cdkID:{礼品ID}` - 存储礼品详细信息

### 2.3 缓存操作
主要使用以下Redis命令:
- `HMGET/HMSET` - 批量获取/设置Hash字段
- `HGET/HSET` - 获取/设置单个Hash字段
- `DEL` - 删除缓存
- `EXPIRE` - 设置键过期时间

## 3. 各服务器模块存储技术使用分析

### 3.1 CentralServer

#### 数据库使用
CentralServer是系统中数据库使用最复杂的服务器，采用多线程异步数据库操作:

1. **用户缓存数据库线程** (`m_UserCacheDBActiveWrapper`)
   - 专门处理用户数据的保存和更新
   - 使用独立线程处理，回调函数为`UserCacheDBAsynHandler`
   - 初始化时执行`DBAsyn_QueryWhenThreadBegin`加载必要数据

2. **CDK数据库线程** (`m_CdkeyWrapper`)
   - 专门处理CDK相关操作
   - 使用独立线程，回调函数为`UserAskDBAsynHandler`
   - 初始化时执行`CDKThreadBeginCallback`

3. **用户请求处理线程池** (`m_pUserAskDBActiveWrapperVec`)
   - 包含`gThread`(值为2)个DBActiveWrapper
   - 使用负载均衡算法选择负载最低的线程处理请求
   - 处理用户即时请求(如登录、查询等)

#### 缓存使用
1. **用户数据缓存**:
   - 登录时从Redis加载用户缓存数据
   - 包括: guid, nickname, runebag, runeslot, hero, friend, black, item, mail, diamond, gold等
   - 使用`redisLoginCallBack`处理Redis响应

2. **CDK缓存**:
   - 使用两个回调函数: `redisCheckGiftCallBack`和`redisGetGiftInfoCallBack`
   - 实现CDK验证和礼品信息获取的异步流程

3. **Redis订阅**:
   - 通过`InitRedisSucscribe`初始化键空间事件订阅
   - 使用`redisSubsribeCallBack`处理键过期事件

#### 读写分离策略
- **写操作**: 主要通过`m_UserCacheDBActiveWrapper`异步执行
- **读操作**: 
  - 优先从Redis缓存读取
  - 缓存未命中时从MySQL数据库加载
  - 使用`m_pUserAskDBActiveWrapperVec`线程池处理读请求

#### 数据持久化策略
1. **定时保存**:
   - 用户在战斗状态下会定期调用`CheckDbSaveTimer`
   - 通过`DBPoster_UpdateUser`将用户数据异步保存到数据库

2. **离线保存**:
   - 用户下线时(`OnOffline`)会触发数据保存
   - 保存到Redis缓存并设置延迟删除时间

3. **手动保存**:
   - 管理员可通过命令`s`触发`PostSaveCmd`保存所有在线用户数据

#### 存储的数据类型
1. **用户基础数据**:
   - 用户ID、昵称、头像等基本信息
   - 金币、钻石等虚拟货币
   - 用户等级、经验值

2. **游戏数据**:
   - 英雄列表及属性
   - 符文数据(runebag, runeslot)
   - 背包物品(item)
   - 邮件数据(mail)

3. **社交数据**:
   - 好友列表(friend)
   - 黑名单(black)

4. **战斗相关数据**:
   - 战斗统计信息
   - 任务进度
   - 成就数据

5. **系统数据**:
   - 公告信息(Notice)
   - CDK数据
   - 礼品码信息

### 3.2 LoginServer

#### 数据库使用
- **组件**: 使用`CLSAccountMgr`管理账户数据
- **连接**: 通过`IDBConnector`直接连接数据库
- **功能**: 主要处理账户验证和登录认证

#### 缓存使用
- 未发现Redis缓存使用，可能直接从数据库读取

#### 存储的数据类型
- 账户认证信息
- 登录日志

### 3.3 GateServer

#### 数据库使用
- GateServer主要作为消息网关，不直接操作数据库
- 数据库操作委托给其他服务器(CentralServer, SceneServer等)

#### 缓存使用
- 不直接使用缓存，主要维护用户会话状态

### 3.4 SceneServer

#### 数据库使用
- SceneServer专注于战斗逻辑，不直接操作数据库
- 战斗结果和数据变化通过消息发送给CentralServer处理

#### 缓存使用
- 可能使用内存缓存维护战斗状态，但未发现持久化缓存使用

### 3.5 LogServer

#### 数据库使用
- 主要功能是日志收集和处理
- 可能使用数据库存储日志数据(需进一步确认)

### 3.6 BalanceServer

#### 数据库使用
- 负载均衡服务器，不直接操作数据库
- 主要维护服务器负载状态的内存数据

## 4. 数据同步与一致性保证

### 4.1 数据同步流程
1. **用户登录流程**:
   ```
   客户端 → GateServer → CentralServer
   CentralServer → Redis(检查缓存) → MySQL(缓存未命中)
   MySQL → CentralServer → Redis(更新缓存) → 客户端
   ```

2. **数据更新流程**:
   ```
   客户端 → GateServer → CentralServer/SceneServer
   CentralServer → Redis(更新缓存) → 异步队列 → MySQL
   ```

### 4.2 一致性保证机制
1. **异步写入**: 使用DBActiveWrapper保证数据库操作的异步性和可靠性
2. **缓存更新**: 数据变更时同步更新Redis缓存
3. **负载均衡**: 使用多个数据库线程分散负载
4. **错误处理**: 数据库连接失败时自动重连

## 5. 读写分离实现

### 5.1 读写分离架构
系统采用以下读写分离策略:
- **读操作**:
  - 优先从Redis缓存读取
  - 缓存未命中时从MySQL读取
  - 使用专用线程池(`m_pUserAskDBActiveWrapperVec`)处理

- **写操作**:
  - 统一通过`m_UserCacheDBActiveWrapper`异步执行
  - 同时更新Redis缓存和MySQL数据库
  - 使用消息队列保证写操作顺序

### 5.2 读写分离优势
1. 提高系统响应速度(缓存优先)
2. 降低数据库负载(分散读写操作)
3. 提高系统可用性(部分组件故障不影响整体)

## 6. 定时写入DB策略

### 6.1 定时保存机制
系统采用以下定时保存策略:
1. **战斗中定时保存**:
   - 用户在战斗状态下定期保存数据
   - 通过`CheckDbSaveTimer`实现

2. **离线保存**:
   - 用户下线时保存数据
   - 设置延迟删除时间避免频繁上下线

3. **定期全量保存**:
   - 通过管理员命令触发全量保存
   - 可配置定时任务自动保存

### 6.2 保存触发条件
- 用户战斗状态变化
- 用户离线
- 管理员命令
- 系统定时任务
- 服务器关闭时

## 7. 迁移到Java的建议

### 7.1 技术选型
1. **数据库**: MySQL + Spring Data JPA/Hibernate
2. **缓存**: Redis + Spring Cache
3. **异步处理**: Spring @Async + CompletableFuture
4. **消息队列**: RabbitMQ/Kafka(替代现有的Buffer队列)

### 7.2 架构建议
1. **读写分离**: 使用Spring Boot实现多数据源配置
2. **缓存策略**: 使用Spring Cache + Redis实现多级缓存
3. **异步操作**: 使用Spring @Async实现数据库异步操作
4. **连接池**: 使用HikariCP管理数据库连接

### 7.3 数据一致性
1. 使用分布式锁保证数据一致性
2. 实现缓存失效和更新策略
3. 使用事务保证数据完整性

### 7.4 性能优化
1. 使用连接池优化数据库连接
2. 实现智能缓存预热和失效策略
3. 使用批处理减少数据库交互次数
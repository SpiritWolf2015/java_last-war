# Last War Java服务器数据库ER图设计

## 概述

本文档描述了Last War Java服务器的数据库设计和实体关系(ER)图。数据库包含15张核心表，分为5个主要模块：
1. 玩家相关表 (5张)
2. 队伍相关表 (3张)
3. 战斗相关表 (3张)
4. NPC相关表 (2张)
5. 系统配置表 (2张)

## 实体关系图

```mermaid
erDiagram
    %% 玩家相关表
    players {
        bigint player_id PK
        varchar username
        varchar password_hash
        varchar salt
        varchar nickname
        int level
        bigint experience
        int vip_level
        timestamp last_login_time
        timestamp create_time
        boolean is_online
    }
    
    player_attributes {
        bigint id PK
        bigint player_id FK
        int attribute_type
        int base_value
        int current_value
        timestamp created_at
    }
    
    player_inventory {
        bigint id PK
        bigint player_id FK
        bigint item_id
        varchar item_name
        int item_type
        int quantity
        boolean is_equipped
        timestamp created_at
    }
    
    player_achievements {
        bigint id PK
        bigint player_id FK
        int achievement_id
        varchar achievement_name
        int progress
        boolean is_completed
        timestamp completed_at
    }
    
    player_friends {
        bigint id PK
        bigint player_id FK
        bigint friend_id FK
        tinyint status
        timestamp request_time
    }
    
    %% 队伍相关表
    teams {
        bigint team_id PK
        varchar team_name
        bigint leader_player_id FK
        int max_members
        int current_members
        int team_level
        timestamp create_time
    }
    
    team_members {
        bigint id PK
        bigint team_id FK
        bigint player_id FK
        tinyint role
        timestamp join_time
        int contribution
    }
    
    team_invitations {
        bigint id PK
        bigint team_id FK
        bigint inviter_id FK
        bigint invitee_id FK
        tinyint status
        timestamp invite_time
    }
    
    %% 战斗相关表
    battles {
        bigint battle_id PK
        tinyint battle_type
        int map_id
        tinyint status
        timestamp start_time
        timestamp end_time
        tinyint winner_side
        bigint winner_id
    }
    
    battle_participants {
        bigint id PK
        bigint battle_id FK
        bigint player_id FK
        tinyint side
        boolean is_survived
        int kills
        int deaths
    }
    
    battle_events {
        bigint id PK
        bigint battle_id FK
        timestamp event_time
        bigint source_id
        bigint target_id
        tinyint event_type
        int sequence_number
    }
    
    %% NPC相关表
    npc_configs {
        bigint npc_id PK
        varchar npc_name
        tinyint npc_type
        int level
        int health
        int attack
        int defense
        tinyint behavior_type
        text ai_config
    }
    
    npc_instances {
        bigint instance_id PK
        bigint npc_id FK
        int map_id
        int position_x
        int position_y
        int position_z
        boolean is_alive
        timestamp spawn_time
    }
    
    %% 系统配置表
    game_configs {
        int config_id PK
        varchar config_key
        text config_value
        varchar config_type
        varchar config_group
    }
    
    game_logs {
        bigint log_id PK
        tinyint log_type
        bigint player_id FK
        varchar session_id
        varchar action
        text description
        timestamp created_at
    }
    
    %% 关系定义
    players ||--o{ player_attributes : "has"
    players ||--o{ player_inventory : "has"
    players ||--o{ player_achievements : "has"
    players ||--o{ player_friends : "has"
    players ||--o{ teams : "leads"
    players ||--o{ team_members : "joins"
    players ||--o{ team_invitations : "invites"
    players ||--o{ battle_participants : "participates"
    players ||--o{ game_logs : "generates"
    
    players }o--o{ player_friends : "friends"
    
    teams ||--o{ team_members : "contains"
    teams ||--o{ team_invitations : "sends"
    
    battles ||--o{ battle_participants : "has"
    battles ||--o{ battle_events : "generates"
    
    npc_configs ||--o{ npc_instances : "creates"
```

## 表关系详细说明

### 1. 玩家相关表关系

1. **players 与 player_attributes**: 一对多关系
   - 一个玩家可以拥有多种属性（攻击力、防御力、生命值等）
   - 通过 `player_id` 关联

2. **players 与 player_inventory**: 一对多关系
   - 一个玩家可以拥有多个物品
   - 通过 `player_id` 关联

3. **players 与 player_achievements**: 一对多关系
   - 一个玩家可以拥有多个成就
   - 通过 `player_id` 关联

4. **players 与 player_friends**: 一对多关系（自引用）
   - 一个玩家可以拥有多个好友
   - 通过 `player_id` 和 `friend_id` 关联，都指向 `players` 表

### 2. 队伍相关表关系

1. **teams 与 players**: 一对一关系（队长）
   - 一个队伍有一个队长
   - 通过 `leader_player_id` 关联

2. **teams 与 team_members**: 一对多关系
   - 一个队伍可以有多个成员
   - 通过 `team_id` 关联

3. **teams 与 team_invitations**: 一对多关系
   - 一个队伍可以发送多个邀请
   - 通过 `team_id` 关联

4. **team_members 与 players**: 多对一关系
   - 多个成员属于一个玩家
   - 通过 `player_id` 关联

### 3. 战斗相关表关系

1. **battles 与 battle_participants**: 一对多关系
   - 一场战斗可以有多个参与者
   - 通过 `battle_id` 关联

2. **battles 与 battle_events**: 一对多关系
   - 一场战斗可以产生多个事件
   - 通过 `battle_id` 关联

3. **battle_participants 与 players**: 多对一关系
   - 多个参与者属于一个玩家
   - 通过 `player_id` 关联（可为空，因为可能是NPC）

### 4. NPC相关表关系

1. **npc_configs 与 npc_instances**: 一对多关系
   - 一个NPC配置可以有多个实例
   - 通过 `npc_id` 关联

## 数据类型说明

### 主键类型

- **BIGINT**: 大多数表使用 `BIGINT` 作为主键，支持大量数据
- **INT**: 游戏配置表使用 `INT` 作为主键，配置数量相对较少

### 外键类型

- 所有外键使用 `BIGINT` 类型，确保可以引用各种类型的主键

### 时间类型

- **TIMESTAMP**: 用于记录时间点，支持时区转换
- **INT**: 用于记录持续时间（如重生时间）

### 枚举类型

- **TINYINT**: 用于表示有限选项（如状态、类型等）

### 文本类型

- **VARCHAR**: 固定长度的文本（如名称、描述）
- **TEXT**: 可变长度的文本（如JSON配置、详细描述）

## 索引策略

1. **主键索引**: 所有主键自动创建索引
2. **外键索引**: 所有外键创建索引，提高JOIN性能
3. **查询索引**: 根据常用查询条件创建索引
   - 玩家在线状态查询：`is_online, last_login_time`
   - 战斗参与者查询：`battle_id, side, is_survived`
   - NPC位置查询：`map_id, is_alive, is_active`
   - 战斗事件时间查询：`battle_id, event_time, sequence_number`
   - 成就完成查询：`player_id, is_completed, completed_at`

## 视图设计

创建了以下视图简化复杂查询：

1. **player_full_view**: 玩家完整信息，包括属性、物品、成就、好友数量
2. **team_full_view**: 队伍完整信息，包括队长信息
3. **battle_result_view**: 战斗结果汇总，包括参与者统计

## 约束与事务

1. **外键约束**: 确保数据引用完整性
2. **级联删除**: 适当使用ON DELETE CASCADE保持数据一致性
3. **唯一约束**: 防止重复数据（如玩家-成就组合）
4. **非空约束**: 确保关键字段不为空

## 性能考虑

1. **分区策略**: 
   - 大表（如battle_events）可按时间分区
   - 日志表按时间分区便于归档

2. **缓存策略**:
   - 静态数据（如npc_configs）适合缓存
   - 玩家数据需要考虑一致性

3. **读写分离**:
   - 查询多（如玩家状态）可使用从库
   - 更新频繁（如战斗数据）使用主库

## 扩展性设计

1. **水平扩展**: 大表可按玩家ID范围分片
2. **垂直扩展**: 关系表可拆分为独立数据库
3. **历史数据**: 定期归档旧数据，保持主表轻量

## 安全考虑

1. **敏感数据**: 密码使用哈希+盐值存储
2. **访问控制**: 不同角色有不同数据访问权限
3. **审计日志**: 关键操作记录日志
4. **备份策略**: 定期备份，特别是玩家数据

## 数据迁移

1. **版本控制**: 数据库变更通过版本脚本管理
2. **兼容性**: 新增字段使用默认值，保持向后兼容
3. **回滚方案**: 每个变更都有对应的回滚脚本
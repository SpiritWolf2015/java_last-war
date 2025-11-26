-- Last War Java服务器数据库设计
-- Phase 4.3 数据库持久化集成
-- 创建时间: 2025-11-26
-- 
-- 数据库架构说明:
-- 1. 使用MySQL作为主数据库
-- 2. Redis作为缓存层
-- 3. 共15张核心表，覆盖游戏主要功能

-- 创建数据库
CREATE DATABASE IF NOT EXISTS last_war_java 
DEFAULT CHARACTER SET utf8mb4 
DEFAULT COLLATE utf8mb4_unicode_ci;

USE last_war_java;

-- =====================================================
-- 1. 玩家相关表 (5张)
-- =====================================================

-- 玩家基础信息表
CREATE TABLE players (
    player_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '玩家唯一ID',
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
    password_hash VARCHAR(255) NOT NULL COMMENT '密码哈希',
    salt VARCHAR(32) NOT NULL COMMENT '密码盐值',
    nickname VARCHAR(50) NOT NULL COMMENT '昵称',
    level INT NOT NULL DEFAULT 1 COMMENT '等级',
    experience BIGINT NOT NULL DEFAULT 0 COMMENT '经验值',
    vip_level INT NOT NULL DEFAULT 0 COMMENT 'VIP等级',
    avatar_url VARCHAR(255) COMMENT '头像URL',
    signature VARCHAR(200) COMMENT '个性签名',
    login_count INT NOT NULL DEFAULT 0 COMMENT '登录次数',
    last_login_time TIMESTAMP NULL COMMENT '最后登录时间',
    last_logout_time TIMESTAMP NULL COMMENT '最后登出时间',
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    is_online BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否在线',
    is_banned BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否被禁用',
    ban_reason VARCHAR(200) COMMENT '禁用原因',
    ban_end_time TIMESTAMP NULL COMMENT '禁用结束时间',
    INDEX idx_username (username),
    INDEX idx_level (level),
    INDEX idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='玩家基础信息表';

-- 玩家属性表
CREATE TABLE player_attributes (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    player_id BIGINT NOT NULL COMMENT '玩家ID',
    attribute_type INT NOT NULL COMMENT '属性类型(1:攻击力,2:防御力,3:生命值等)',
    base_value INT NOT NULL DEFAULT 0 COMMENT '基础值',
    current_value INT NOT NULL DEFAULT 0 COMMENT '当前值',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_player_id (player_id),
    INDEX idx_attribute_type (attribute_type),
    UNIQUE KEY uk_player_attribute (player_id, attribute_type),
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='玩家属性表';

-- 玩家背包表
CREATE TABLE player_inventory (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    player_id BIGINT NOT NULL COMMENT '玩家ID',
    item_id BIGINT NOT NULL COMMENT '物品配置ID',
    item_name VARCHAR(100) NOT NULL COMMENT '物品名称',
    item_type INT NOT NULL COMMENT '物品类型(1:武器,2:防具,3:消耗品等)',
    quantity INT NOT NULL DEFAULT 1 COMMENT '数量',
    quality INT NOT NULL DEFAULT 1 COMMENT '品质(1:普通,2:精良,3:稀有等)',
    level INT NOT NULL DEFAULT 1 COMMENT '物品等级',
    is_equipped BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否装备',
    slot_position INT COMMENT '装备槽位',
    attributes TEXT COMMENT '物品属性(JSON格式)',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '获得时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_player_id (player_id),
    INDEX idx_item_id (item_id),
    INDEX idx_item_type (item_type),
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='玩家背包表';

-- 玩家成就表
CREATE TABLE player_achievements (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    player_id BIGINT NOT NULL COMMENT '玩家ID',
    achievement_id INT NOT NULL COMMENT '成就ID',
    achievement_name VARCHAR(100) NOT NULL COMMENT '成就名称',
    progress INT NOT NULL DEFAULT 0 COMMENT '完成进度',
    total_progress INT NOT NULL DEFAULT 1 COMMENT '总进度',
    is_completed BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否完成',
    completed_at TIMESTAMP NULL COMMENT '完成时间',
    claimed_rewards BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否已领取奖励',
    claimed_at TIMESTAMP NULL COMMENT '领取奖励时间',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_player_id (player_id),
    INDEX idx_achievement_id (achievement_id),
    UNIQUE KEY uk_player_achievement (player_id, achievement_id),
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='玩家成就表';

-- 玩家好友表
CREATE TABLE player_friends (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    player_id BIGINT NOT NULL COMMENT '玩家ID',
    friend_id BIGINT NOT NULL COMMENT '好友ID',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态(0:待确认,1:已确认,2:已拒绝)',
    request_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    confirm_time TIMESTAMP NULL COMMENT '确认时间',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_player_id (player_id),
    INDEX idx_friend_id (friend_id),
    UNIQUE KEY uk_player_friend (player_id, friend_id),
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
    FOREIGN KEY (friend_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='玩家好友表';

-- =====================================================
-- 2. 队伍相关表 (3张)
-- =====================================================

-- 队伍表
CREATE TABLE teams (
    team_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '队伍ID',
    team_name VARCHAR(50) NOT NULL COMMENT '队伍名称',
    leader_player_id BIGINT NOT NULL COMMENT '队长ID',
    max_members INT NOT NULL DEFAULT 5 COMMENT '最大成员数',
    current_members INT NOT NULL DEFAULT 1 COMMENT '当前成员数',
    team_level INT NOT NULL DEFAULT 1 COMMENT '队伍等级',
    team_score INT NOT NULL DEFAULT 0 COMMENT '队伍积分',
    description VARCHAR(200) COMMENT '队伍描述',
    is_active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否活跃',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    disband_at TIMESTAMP NULL COMMENT '解散时间',
    INDEX idx_leader_id (leader_player_id),
    INDEX idx_team_level (team_level),
    FOREIGN KEY (leader_player_id) REFERENCES players(player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='队伍表';

-- 队伍成员表
CREATE TABLE team_members (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    team_id BIGINT NOT NULL COMMENT '队伍ID',
    player_id BIGINT NOT NULL COMMENT '玩家ID',
    role TINYINT NOT NULL DEFAULT 0 COMMENT '角色(0:普通成员,1:队长)',
    join_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
    contribution INT NOT NULL DEFAULT 0 COMMENT '贡献值',
    last_active_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最后活跃时间',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_team_id (team_id),
    INDEX idx_player_id (player_id),
    UNIQUE KEY uk_team_member (team_id, player_id),
    FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
    FOREIGN KEY (player_id) REFERENCES players(player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='队伍成员表';

-- 队伍邀请表
CREATE TABLE team_invitations (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    team_id BIGINT NOT NULL COMMENT '队伍ID',
    inviter_id BIGINT NOT NULL COMMENT '邀请人ID',
    invitee_id BIGINT NOT NULL COMMENT '被邀请人ID',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态(0:待处理,1:已接受,2:已拒绝)',
    message VARCHAR(200) COMMENT '邀请消息',
    invite_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '邀请时间',
    response_time TIMESTAMP NULL COMMENT '响应时间',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_team_id (team_id),
    INDEX idx_inviter_id (inviter_id),
    INDEX idx_invitee_id (invitee_id),
    INDEX idx_status (status),
    FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
    FOREIGN KEY (inviter_id) REFERENCES players(player_id),
    FOREIGN KEY (invitee_id) REFERENCES players(player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='队伍邀请表';

-- =====================================================
-- 3. 战斗相关表 (3张)
-- =====================================================

-- 战斗记录表
CREATE TABLE battles (
    battle_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '战斗ID',
    battle_type TINYINT NOT NULL COMMENT '战斗类型(1:PVP,2:PVE,3:公会战等)',
    map_id INT NOT NULL COMMENT '地图ID',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态(0:进行中,1:已结束,2:已取消)',
    start_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
    end_time TIMESTAMP NULL COMMENT '结束时间',
    duration INT COMMENT '持续时长(秒)',
    winner_side TINYINT COMMENT '获胜方(0:蓝方,1:红方)',
    winner_id BIGINT COMMENT '获胜者ID',
    battle_data TEXT COMMENT '战斗数据(JSON格式)',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_battle_type (battle_type),
    INDEX idx_status (status),
    INDEX idx_start_time (start_time),
    INDEX idx_map_id (map_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='战斗记录表';

-- 战斗参与者表
CREATE TABLE battle_participants (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    battle_id BIGINT NOT NULL COMMENT '战斗ID',
    player_id BIGINT COMMENT '玩家ID(PVP时)',
    npc_id BIGINT COMMENT 'NPC ID(PVE时)',
    side TINYINT NOT NULL COMMENT '阵营(0:蓝方,1:红方)',
    is_survived BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否存活',
    kills INT NOT NULL DEFAULT 0 COMMENT '击杀数',
    deaths INT NOT NULL DEFAULT 0 COMMENT '死亡数',
    assists INT NOT NULL DEFAULT 0 COMMENT '助攻数',
    damage_dealt INT NOT NULL DEFAULT 0 COMMENT '造成伤害',
    damage_taken INT NOT NULL DEFAULT 0 COMMENT '承受伤害',
    healing_done INT NOT NULL DEFAULT 0 COMMENT '治疗量',
    score INT NOT NULL DEFAULT 0 COMMENT '战斗得分',
    performance_rating DECIMAL(5,2) COMMENT '表现评分',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_battle_id (battle_id),
    INDEX idx_player_id (player_id),
    INDEX idx_side (side),
    FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE,
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='战斗参与者表';

-- 战斗事件记录表
CREATE TABLE battle_events (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    battle_id BIGINT NOT NULL COMMENT '战斗ID',
    event_time TIMESTAMP NOT NULL COMMENT '事件时间',
    source_id BIGINT COMMENT '事件源ID',
    target_id BIGINT COMMENT '目标ID',
    event_type TINYINT NOT NULL COMMENT '事件类型(1:攻击,2:技能,3:死亡等)',
    event_data TEXT COMMENT '事件数据(JSON格式)',
    sequence_number INT NOT NULL COMMENT '序列号',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_battle_id (battle_id),
    INDEX idx_event_time (event_time),
    INDEX idx_event_type (event_type),
    INDEX idx_sequence_number (sequence_number),
    FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='战斗事件记录表';

-- =====================================================
-- 4. NPC相关表 (2张)
-- =====================================================

-- NPC配置表
CREATE TABLE npc_configs (
    npc_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'NPC ID',
    npc_name VARCHAR(100) NOT NULL COMMENT 'NPC名称',
    npc_type TINYINT NOT NULL COMMENT 'NPC类型(1:普通怪,2:精英怪,3:BOSS等)',
    level INT NOT NULL DEFAULT 1 COMMENT '等级',
    health INT NOT NULL DEFAULT 100 COMMENT '生命值',
    max_health INT NOT NULL DEFAULT 100 COMMENT '最大生命值',
    attack INT NOT NULL DEFAULT 10 COMMENT '攻击力',
    defense INT NOT NULL DEFAULT 5 COMMENT '防御力',
    move_speed INT NOT NULL DEFAULT 100 COMMENT '移动速度',
    attack_speed INT NOT NULL DEFAULT 100 COMMENT '攻击速度',
    attack_range INT NOT NULL DEFAULT 50 COMMENT '攻击范围',
    vision_range INT NOT NULL DEFAULT 100 COMMENT '视野范围',
    behavior_type TINYINT NOT NULL COMMENT '行为类型(1:被动,2:主动,3:守卫等)',
    ai_config TEXT COMMENT 'AI配置(JSON格式)',
    loot_table TEXT COMMENT '掉落表(JSON格式)',
    spawn_points TEXT COMMENT '出生点(JSON格式)',
    is_active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否激活',
    description VARCHAR(200) COMMENT '描述',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_npc_type (npc_type),
    INDEX idx_level (level),
    INDEX idx_behavior_type (behavior_type),
    INDEX idx_is_active (is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='NPC配置表';

-- NPC实例表
CREATE TABLE npc_instances (
    instance_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '实例ID',
    npc_id BIGINT NOT NULL COMMENT 'NPC配置ID',
    instance_name VARCHAR(100) COMMENT '实例名称',
    map_id INT NOT NULL COMMENT '地图ID',
    position_x INT NOT NULL DEFAULT 0 COMMENT 'X坐标',
    position_y INT NOT NULL DEFAULT 0 COMMENT 'Y坐标',
    position_z INT NOT NULL DEFAULT 0 COMMENT 'Z坐标',
    current_health INT NOT NULL COMMENT '当前生命值',
    is_alive BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否存活',
    is_active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否激活',
    current_state TINYINT NOT NULL DEFAULT 0 COMMENT '当前状态(0:空闲,1:战斗,2:巡逻等)',
    target_id BIGINT COMMENT '当前目标ID',
    spawn_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    last_update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    death_time TIMESTAMP NULL COMMENT '死亡时间',
    respawn_time INT COMMENT '重生时间(秒)',
    ai_state TEXT COMMENT 'AI状态(JSON格式)',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_npc_id (npc_id),
    INDEX idx_map_id (map_id),
    INDEX idx_is_alive (is_alive),
    INDEX idx_is_active (is_active),
    INDEX idx_current_state (current_state),
    FOREIGN KEY (npc_id) REFERENCES npc_configs(npc_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='NPC实例表';

-- =====================================================
-- 5. 系统配置表 (2张)
-- =====================================================

-- 游戏配置表
CREATE TABLE game_configs (
    config_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '配置ID',
    config_key VARCHAR(100) NOT NULL UNIQUE COMMENT '配置键',
    config_value TEXT NOT NULL COMMENT '配置值',
    config_type VARCHAR(20) NOT NULL DEFAULT 'STRING' COMMENT '配置类型(STRING,INT,BOOL,JSON)',
    config_group VARCHAR(50) NOT NULL COMMENT '配置分组',
    description VARCHAR(200) COMMENT '配置描述',
    is_editable BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否可编辑',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_config_group (config_group),
    INDEX idx_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='游戏配置表';

-- 游戏日志表
CREATE TABLE game_logs (
    log_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
    log_type TINYINT NOT NULL COMMENT '日志类型(1:登录,2:战斗,3:交易,4:系统等)',
    player_id BIGINT COMMENT '玩家ID',
    session_id VARCHAR(100) COMMENT '会话ID',
    ip_address VARCHAR(45) COMMENT 'IP地址',
    user_agent VARCHAR(500) COMMENT '用户代理',
    action VARCHAR(100) COMMENT '操作',
    description TEXT COMMENT '描述',
    log_data TEXT COMMENT '日志数据(JSON格式)',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_log_type (log_type),
    INDEX idx_player_id (player_id),
    INDEX idx_created_at (created_at),
    INDEX idx_session_id (session_id),
    FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='游戏日志表';

-- =====================================================
-- 插入初始数据
-- =====================================================

-- 插入基础游戏配置
INSERT INTO game_configs (config_key, config_value, config_type, config_group, description) VALUES
('server.max_players', '1000', 'INT', 'server', '服务器最大玩家数'),
('server.welcome_message', '欢迎来到Last War Java服务器!', 'STRING', 'server', '服务器欢迎消息'),
('battle.max_duration', '1800', 'INT', 'battle', '战斗最大持续时间(秒)'),
('player.default_health', '100', 'INT', 'player', '玩家默认生命值'),
('player.default_attack', '10', 'INT', 'player', '玩家默认攻击力'),
('player.default_defense', '5', 'INT', 'player', '玩家默认防御力'),
('npc.respawn_time', '300', 'INT', 'npc', 'NPC默认重生时间(秒)'),
('team.max_members', '5', 'INT', 'team', '队伍最大成员数'),
('inventory.max_slots', '50', 'INT', 'inventory', '背包最大格子数'),
('experience.level_base', '1000', 'INT', 'player', '等级升级基础经验值');

-- =====================================================
-- 创建索引优化查询性能
-- =====================================================

-- 玩家在线状态优化索引
CREATE INDEX idx_players_online_status ON players(is_online, last_login_time);

-- 战斗参与性能优化索引
CREATE INDEX idx_battle_participants_performance ON battle_participants(battle_id, side, is_survived);

-- NPC实例位置优化索引
CREATE INDEX idx_npc_instances_location ON npc_instances(map_id, is_alive, is_active);

-- 战斗事件时间优化索引
CREATE INDEX idx_battle_events_timeline ON battle_events(battle_id, event_time, sequence_number);

-- 成就完成状态优化索引
CREATE INDEX idx_player_achievements_completion ON player_achievements(player_id, is_completed, completed_at);

-- =====================================================
-- 创建视图简化查询
-- =====================================================

-- 玩家完整信息视图
CREATE VIEW player_full_view AS
SELECT 
    p.player_id,
    p.username,
    p.nickname,
    p.level,
    p.experience,
    p.vip_level,
    p.is_online,
    p.last_login_time,
    p.create_time,
    COUNT(DISTINCT pa.attribute_type) AS attribute_count,
    COUNT(DISTINCT inv.id) AS inventory_count,
    COUNT(DISTINCT ach.id) AS achievement_count,
    COUNT(DISTINCT f.id) AS friend_count
FROM 
    players p
LEFT JOIN 
    player_attributes pa ON p.player_id = pa.player_id
LEFT JOIN 
    player_inventory inv ON p.player_id = inv.player_id
LEFT JOIN 
    player_achievements ach ON p.player_id = ach.player_id
LEFT JOIN 
    player_friends f ON p.player_id = f.player_id AND f.status = 1
GROUP BY p.player_id;

-- 队伍完整信息视图
CREATE VIEW team_full_view AS
SELECT 
    t.team_id,
    t.team_name,
    t.leader_player_id,
    t.current_members,
    t.max_members,
    t.team_level,
    t.team_score,
    t.is_active,
    p.username AS leader_name,
    p.nickname AS leader_nickname,
    t.create_time
FROM 
    teams t
LEFT JOIN 
    players p ON t.leader_player_id = p.player_id;

-- 战斗结果视图
CREATE VIEW battle_result_view AS
SELECT 
    b.battle_id,
    b.battle_type,
    b.map_id,
    b.status,
    b.start_time,
    b.end_time,
    b.duration,
    b.winner_side,
    COUNT(bp.id) AS participant_count,
    SUM(CASE WHEN bp.side = 0 THEN 1 ELSE 0 END) AS blue_team_count,
    SUM(CASE WHEN bp.side = 1 THEN 1 ELSE 0 END) AS red_team_count,
    SUM(CASE WHEN bp.is_survived = 1 AND bp.side = 0 THEN 1 ELSE 0 END) AS blue_survivors,
    SUM(CASE WHEN bp.is_survived = 1 AND bp.side = 1 THEN 1 ELSE 0 END) AS red_survivors
FROM 
    battles b
LEFT JOIN 
    battle_participants bp ON b.battle_id = bp.battle_id
GROUP BY b.battle_id;

COMMIT;
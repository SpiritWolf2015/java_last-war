-- 玩家主表
CREATE TABLE IF NOT EXISTS players (
  player_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  salt VARCHAR(64) NOT NULL,
  nickname VARCHAR(50),
  head_id INT DEFAULT 1,
  gender TINYINT DEFAULT 1,
  level INT DEFAULT 1,
  experience BIGINT DEFAULT 0,
  gold BIGINT DEFAULT 0,
  diamond BIGINT DEFAULT 0,
  gems BIGINT DEFAULT 0,
  power INT DEFAULT 100,

  max_power BIGINT DEFAULT 100,
  last_power_recover_time DATETIME,
  battle_power INT DEFAULT 0,
  win_count INT DEFAULT 0,
  lose_count INT DEFAULT 0,
  rank_score INT DEFAULT 0,
  rank_tier INT DEFAULT 0,
  status VARCHAR(20) DEFAULT 'OFFLINE',
  last_login_time DATETIME,
  last_logout_time DATETIME,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  is_vip BOOLEAN DEFAULT FALSE,
  vip_level INT DEFAULT 0,
  vip_expire_time DATETIME,
  remarks VARCHAR(500),
  is_online BOOLEAN DEFAULT FALSE,
  guild_id BIGINT,
  main_character_id BIGINT,
  INDEX idx_players_username (username),
  INDEX idx_players_status (status),
  INDEX idx_players_rank (rank_score)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 玩家属性表
CREATE TABLE IF NOT EXISTS player_attributes (
  attribute_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  player_id BIGINT NOT NULL,
  attribute_type INT NOT NULL,
  base_value INT DEFAULT 0,
  current_value INT DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
  INDEX idx_player_attributes_player (player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 玩家背包表
CREATE TABLE IF NOT EXISTS player_inventory (
  inventory_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  player_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  item_name VARCHAR(128),
  item_type INT,
  quantity INT DEFAULT 0,
  is_equipped BOOLEAN DEFAULT FALSE,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uniq_player_item (player_id, item_id),
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
  INDEX idx_player_inventory_player (player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 玩家成就表
CREATE TABLE IF NOT EXISTS player_achievements (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  player_id BIGINT NOT NULL,
  achievement_id INT NOT NULL,
  achievement_name VARCHAR(100) NOT NULL,
  progress INT NOT NULL DEFAULT 0,
  total_progress INT NOT NULL DEFAULT 1,
  is_completed BOOLEAN NOT NULL DEFAULT FALSE,
  completed_at DATETIME,
  claimed_rewards BOOLEAN NOT NULL DEFAULT FALSE,
  claimed_at DATETIME,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
  UNIQUE KEY uniq_player_achievement (player_id, achievement_id),
  INDEX idx_player_achievements_player (player_id),
  INDEX idx_player_achievements_achievement (achievement_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 玩家好友表
CREATE TABLE IF NOT EXISTS player_friends (
  player_id BIGINT NOT NULL,
  friend_id BIGINT NOT NULL,
  status TINYINT DEFAULT 0,
  request_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (player_id, friend_id),
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
  FOREIGN KEY (friend_id) REFERENCES players(player_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 队伍表
CREATE TABLE IF NOT EXISTS teams (
  team_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  team_name VARCHAR(64) NOT NULL,
  leader_player_id BIGINT NOT NULL,
  max_members INT DEFAULT 5,
  current_members INT DEFAULT 0,
  team_level INT DEFAULT 1,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (leader_player_id) REFERENCES players(player_id) ON DELETE SET NULL,
  INDEX idx_team_leader (leader_player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 队伍成员表
CREATE TABLE IF NOT EXISTS team_members (
  member_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  team_id BIGINT NOT NULL,
  player_id BIGINT NOT NULL,
  role TINYINT DEFAULT 0,
  join_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  contribution INT DEFAULT 0,
  UNIQUE KEY uniq_team_member (team_id, player_id),
  FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
  INDEX idx_team_members_player (player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 队伍邀请表
CREATE TABLE IF NOT EXISTS team_invitations (
  invitation_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  team_id BIGINT NOT NULL,
  inviter_id BIGINT NOT NULL,
  invitee_id BIGINT NOT NULL,
  status TINYINT DEFAULT 0,
  invite_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
  FOREIGN KEY (inviter_id) REFERENCES players(player_id) ON DELETE CASCADE,
  FOREIGN KEY (invitee_id) REFERENCES players(player_id) ON DELETE CASCADE,
  INDEX idx_team_invitations_invitee (invitee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 战斗表
CREATE TABLE IF NOT EXISTS battles (
  battle_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  battle_type TINYINT NOT NULL,
  map_id INT NOT NULL,
  status TINYINT DEFAULT 0,
  start_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  end_time DATETIME,
  winner_side TINYINT,
  winner_id BIGINT,
  FOREIGN KEY (winner_id) REFERENCES players(player_id) ON DELETE SET NULL,
  INDEX idx_battles_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 战斗参与者表
CREATE TABLE IF NOT EXISTS battle_participants (
  participant_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  battle_id BIGINT NOT NULL,
  player_id BIGINT,
  side TINYINT NOT NULL,
  is_survived BOOLEAN DEFAULT FALSE,
  kills INT DEFAULT 0,
  deaths INT DEFAULT 0,
  FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE,
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE SET NULL,
  INDEX idx_battle_participants_battle (battle_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 战斗事件表
CREATE TABLE IF NOT EXISTS battle_events (
  event_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  battle_id BIGINT NOT NULL,
  event_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  source_id BIGINT,
  target_id BIGINT,
  event_type TINYINT NOT NULL,
  sequence_number INT NOT NULL,
  FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE,
  INDEX idx_battle_events_battle (battle_id, sequence_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- NPC配置表
CREATE TABLE IF NOT EXISTS npc_configs (
  npc_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  npc_name VARCHAR(64) NOT NULL,
  npc_type TINYINT NOT NULL,
  level INT DEFAULT 1,
  health INT DEFAULT 0,
  attack INT DEFAULT 0,
  defense INT DEFAULT 0,
  behavior_type TINYINT DEFAULT 0,
  ai_config TEXT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- NPC实例表
CREATE TABLE IF NOT EXISTS npc_instances (
  instance_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  npc_id BIGINT NOT NULL,
  map_id INT NOT NULL,
  position_x INT DEFAULT 0,
  position_y INT DEFAULT 0,
  position_z INT DEFAULT 0,
  is_alive BOOLEAN DEFAULT TRUE,
  spawn_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (npc_id) REFERENCES npc_configs(npc_id) ON DELETE CASCADE,
  INDEX idx_npc_instances_map (map_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 系统配置表
CREATE TABLE IF NOT EXISTS game_configs (
  config_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  config_key VARCHAR(64) NOT NULL UNIQUE,
  config_value TEXT NOT NULL,
  config_type VARCHAR(32),
  config_group VARCHAR(32)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 游戏日志表
CREATE TABLE IF NOT EXISTS game_logs (
  log_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  log_type TINYINT NOT NULL,
  player_id BIGINT,
  session_id VARCHAR(64),
  action VARCHAR(64),
  description TEXT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE SET NULL,
  INDEX idx_game_logs_player (player_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- central 12 个 CrudRepository 子接口的实体表（列名对齐 @Column）。
-- 11 张表：User 与 Player 共用 players；player_achievements 已在上方定义。
-- ============================================================

-- 玩家英雄表
CREATE TABLE IF NOT EXISTS gameuser_hero (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT,
  hero_id INT,
  hero_end_time BIGINT,
  hero_buy_time BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 背包表
CREATE TABLE IF NOT EXISTS inventory (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  player_id BIGINT,
  max_slots INT,
  used_slots INT,
  create_time BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 背包物品堆表
CREATE TABLE IF NOT EXISTS item_stack (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  inventory_id BIGINT,
  item_id BIGINT,
  quantity INT,
  create_time BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 任务进度表
CREATE TABLE IF NOT EXISTS quest_progress (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  player_id BIGINT,
  quest_id BIGINT,
  status VARCHAR(32),
  progress INT,
  accept_time BIGINT,
  finish_time BIGINT,
  complete_time BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 物品定义表
CREATE TABLE IF NOT EXISTS item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(128),
  description VARCHAR(512),
  type VARCHAR(64),
  max_stack INT,
  stackable BOOLEAN DEFAULT FALSE,
  usable BOOLEAN DEFAULT FALSE,
  tradable BOOLEAN DEFAULT FALSE,
  sell_price INT,
  icon_id INT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 公会表
CREATE TABLE IF NOT EXISTS guild (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(64),
  description VARCHAR(512),
  leader_id BIGINT,
  level INT,
  exp INT,
  member_count INT,
  max_members INT,
  create_time BIGINT,
  announcement VARCHAR(512),
  icon_id INT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 角色表
CREATE TABLE IF NOT EXISTS characters (
  character_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT,
  character_name VARCHAR(64),
  character_class INT,
  level INT,
  exp BIGINT,
  attack INT,
  defense INT,
  health INT,
  max_health INT,
  speed INT,
  intelligence INT,
  stamina INT,
  battle_power INT,
  equip_ids VARCHAR(512),
  skill_ids VARCHAR(512),
  create_time DATETIME,
  update_time DATETIME,
  is_main BOOLEAN DEFAULT FALSE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 任务定义表
CREATE TABLE IF NOT EXISTS quests (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(128),
  description VARCHAR(512),
  type VARCHAR(64),
  level_required INT,
  target_value INT,
  gold_reward INT,
  diamond_reward INT,
  exp_reward INT,
  prerequisites TEXT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 公会成员表
CREATE TABLE IF NOT EXISTS guild_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  guild_id BIGINT,
  player_id BIGINT,
  player_name VARCHAR(64),
  level INT,
  role VARCHAR(32),
  contribution INT,
  join_time BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- players 表按 User / Player 字段并集补列（既有定义保持不变，已存在的列可跳过）。
ALTER TABLE players ADD COLUMN total_battle_count INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_kills INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_deaths INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_assists INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_destroy_buildings INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_last_hits INT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_diamond_used BIGINT DEFAULT 0;
ALTER TABLE players ADD COLUMN total_gold_used BIGINT DEFAULT 0;
ALTER TABLE players ADD COLUMN password VARCHAR(255);
ALTER TABLE players ADD COLUMN email VARCHAR(255);
ALTER TABLE players ADD COLUMN nick_name VARCHAR(50);
ALTER TABLE players ADD COLUMN avatar_url VARCHAR(255);

-- 新手教学进度表（对齐 C++ conf/dbsql/fball_gamedb.sql:64-69）。
CREATE TABLE IF NOT EXISTS gameuser_guide (
  obj_id BIGINT PRIMARY KEY,
  obj_cs_guide_com_steps VARCHAR(128),
  obj_ss_battle_steps VARCHAR(128)
);

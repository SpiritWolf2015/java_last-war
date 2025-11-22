-- 用户表
CREATE TABLE IF NOT EXISTS users (
  user_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  nickname VARCHAR(50),
  level INT DEFAULT 1,
  exp BIGINT DEFAULT 0,
  gold BIGINT DEFAULT 0,
  gems BIGINT DEFAULT 0,
  power INT DEFAULT 100,
  max_power BIGINT DEFAULT 100,
  last_power_recover_time DATETIME,
  guild_id BIGINT,
  main_character_id BIGINT,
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
  INDEX idx_username (username),
  INDEX idx_status (status),
  INDEX idx_rank_score (rank_score),
  INDEX idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 角色表
CREATE TABLE IF NOT EXISTS characters (
  character_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  character_name VARCHAR(50) NOT NULL,
  character_class INT NOT NULL,
  level INT DEFAULT 1,
  exp BIGINT DEFAULT 0,
  attack INT DEFAULT 10,
  defense INT DEFAULT 10,
  health INT DEFAULT 100,
  max_health INT DEFAULT 100,
  speed INT DEFAULT 10,
  intelligence INT DEFAULT 10,
  stamina INT DEFAULT 100,
  battle_power INT DEFAULT 100,
  equip_ids VARCHAR(500),
  skill_ids VARCHAR(500),
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  is_main BOOLEAN DEFAULT FALSE,
  UNIQUE KEY unique_character_name (user_id, character_name),
  INDEX idx_user_id (user_id),
  INDEX idx_level (level),
  INDEX idx_battle_power (battle_power),
  FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 公会表
CREATE TABLE IF NOT EXISTS guilds (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL UNIQUE,
  description VARCHAR(200),
  leader_id BIGINT NOT NULL,
  level INT DEFAULT 1,
  exp INT DEFAULT 0,
  member_count INT DEFAULT 0,
  max_members INT DEFAULT 50,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  announcement VARCHAR(200),
  icon_id INT DEFAULT 1,
  INDEX idx_leader_id (leader_id),
  INDEX idx_create_time (create_time),
  FOREIGN KEY (leader_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 公会成员表
CREATE TABLE IF NOT EXISTS guild_members (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  guild_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  position VARCHAR(20),
  join_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY unique_guild_member (guild_id, user_id),
  INDEX idx_guild_id (guild_id),
  INDEX idx_user_id (user_id),
  FOREIGN KEY (guild_id) REFERENCES guilds(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 战斗记录表
CREATE TABLE IF NOT EXISTS battle_records (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  battle_id BIGINT,
  player1_id BIGINT,
  player2_id BIGINT,
  winner_id BIGINT,
  player1_score INT,
  player2_score INT,
  battle_duration BIGINT,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_player1_id (player1_id),
  INDEX idx_player2_id (player2_id),
  INDEX idx_winner_id (winner_id),
  INDEX idx_create_time (create_time),
  FOREIGN KEY (player1_id) REFERENCES users(user_id) ON DELETE SET NULL,
  FOREIGN KEY (player2_id) REFERENCES users(user_id) ON DELETE SET NULL,
  FOREIGN KEY (winner_id) REFERENCES users(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 背包表
CREATE TABLE IF NOT EXISTS inventories (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL UNIQUE,
  capacity INT DEFAULT 100,
  used_capacity INT DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 背包物品表
CREATE TABLE IF NOT EXISTS inventory_items (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  inventory_id BIGINT NOT NULL,
  item_id INT NOT NULL,
  quantity INT DEFAULT 1,
  position INT,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_inventory_id (inventory_id),
  INDEX idx_item_id (item_id),
  FOREIGN KEY (inventory_id) REFERENCES inventories(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 任务表
CREATE TABLE IF NOT EXISTS quests (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  quest_template_id INT NOT NULL,
  status VARCHAR(20) DEFAULT 'NOT_STARTED',
  progress INT DEFAULT 0,
  start_time DATETIME,
  finish_time DATETIME,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user_id (user_id),
  INDEX idx_status (status),
  FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

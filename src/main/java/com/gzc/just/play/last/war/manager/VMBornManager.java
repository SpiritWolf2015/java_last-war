package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.NPC;
import com.gzc.just.play.last.war.game.UnitCamp;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 虚拟怪物出生管理器
 * 对应C++中的CSSVMBornMgr
 */
public class VMBornManager {
    private static final Logger logger = LoggerFactory.getLogger(VMBornManager.class);
    
    private final Battle battle;
    private final BattleManager battleManager;
    
    // 怪物出生点配置
    private final Map<Integer, SpawnPoint> spawnPoints = new ConcurrentHashMap<>();
    
    // 当前已出生的怪物
    private final Map<Long, NPC> spawnedMonsters = new ConcurrentHashMap<>();
    
    // 下一次出生时间
    private long nextSpawnTime = 0;
    
    public VMBornManager(Battle battle, BattleManager battleManager) {
        this.battle = battle;
        this.battleManager = battleManager;
        initializeSpawnPoints();
    }
    
    /**
     * 初始化出生点
     */
    private void initializeSpawnPoints() {
        // 这里应该从配置文件加载出生点
        // 为了简化，我们直接创建一些出生点
        
        // 野区怪物出生点
        spawnPoints.put(1, new SpawnPoint(1, new Vector3D(200, 0, 200), UnitCamp.NEUTRAL, 10000)); // 10秒刷新
        spawnPoints.put(2, new SpawnPoint(2, new Vector3D(800, 0, 200), UnitCamp.NEUTRAL, 10000));
        spawnPoints.put(3, new SpawnPoint(3, new Vector3D(200, 0, 800), UnitCamp.NEUTRAL, 10000));
        spawnPoints.put(4, new SpawnPoint(4, new Vector3D(800, 0, 800), UnitCamp.NEUTRAL, 10000));
        
        // 红蓝Buff出生点
        spawnPoints.put(5, new SpawnPoint(5, new Vector3D(150, 0, 150), UnitCamp.NEUTRAL, 120000)); // 2分钟刷新
        spawnPoints.put(6, new SpawnPoint(6, new Vector3D(850, 0, 150), UnitCamp.NEUTRAL, 120000));
        spawnPoints.put(7, new SpawnPoint(7, new Vector3D(150, 0, 850), UnitCamp.NEUTRAL, 120000));
        spawnPoints.put(8, new SpawnPoint(8, new Vector3D(850, 0, 850), UnitCamp.NEUTRAL, 120000));
        
        // 大龙和主宰出生点
        spawnPoints.put(9, new SpawnPoint(9, new Vector3D(500, 0, 300), UnitCamp.NEUTRAL, 300000)); // 5分钟刷新
        spawnPoints.put(10, new SpawnPoint(10, new Vector3D(500, 0, 700), UnitCamp.NEUTRAL, 300000));
        
        // 初始化下次出生时间
        nextSpawnTime = System.currentTimeMillis() + 30000; // 30秒后开始第一次刷怪
    }
    
    /**
     * 更新怪物出生
     */
    public void update(long currentTime) {
        // 检查是否到了出生时间
        if (currentTime >= nextSpawnTime) {
            // 处理所有出生点
            spawnPoints.values().forEach(spawnPoint -> {
                if (currentTime >= spawnPoint.getNextSpawnTime()) {
                    spawnMonster(spawnPoint);
                }
            });
            
            // 设置下次检查时间
            nextSpawnTime = currentTime + 5000; // 5秒后再次检查
        }
        
        // 清理已死亡的怪物
        cleanupDeadMonsters();
    }
    
    /**
     * 在指定出生点生成怪物
     */
    private void spawnMonster(SpawnPoint spawnPoint) {
        // 检查该位置是否已有怪物
        if (isMonsterAtPosition(spawnPoint.getPosition())) {
            return;
        }
        
        // 创建怪物
        long monsterGuid = battleManager.generateObjectId();
        NPC monster = new NPC(monsterGuid, spawnPoint.getCamp(), spawnPoint.getMonsterTypeId(), 
                            0, battle, battleManager);
        
        // 设置位置
        monster.setPosition(spawnPoint.getPosition());
        
        // 添加到战场
        battle.addGameObject(monster);
        spawnedMonsters.put(monsterGuid, monster);
        
        // 更新出生点下次刷新时间
        spawnPoint.updateNextSpawnTime(System.currentTimeMillis());
        
        logger.info("Spawned monster: guid={}, typeId={}, position={}", 
                   monsterGuid, spawnPoint.getMonsterTypeId(), spawnPoint.getPosition());
    }
    
    /**
     * 检查指定位置是否已有怪物
     */
    private boolean isMonsterAtPosition(Vector3D position) {
        for (NPC monster : spawnedMonsters.values()) {
            if (monster.isDead()) {
                continue;
            }
            
            // 如果距离很近，认为已有怪物
            if (monster.getPosition().distanceTo(position) < 100) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * 清理已死亡的怪物
     */
    private void cleanupDeadMonsters() {
        spawnedMonsters.values().removeIf(monster -> {
            if (monster.isDead()) {
                // 从战场中移除
                battle.removeGameObject(monster.getGuid());
                logger.info("Removed dead monster: guid={}", monster.getGuid());
                return true;
            }
            return false;
        });
    }
    
    /**
     * 重置所有出生点
     */
    public void resetSpawnPoints() {
        long currentTime = System.currentTimeMillis();
        spawnPoints.values().forEach(spawnPoint -> {
            spawnPoint.setNextSpawnTime(currentTime + spawnPoint.getRespawnTime());
        });
    }
    
    /**
     * 出生点内部类
     */
    private static class SpawnPoint {
        private final int id;
        private final int monsterTypeId;
        private final Vector3D position;
        private final UnitCamp camp;
        private final long respawnTime;
        private long nextSpawnTime;
        
        public SpawnPoint(int id, Vector3D position, UnitCamp camp, long respawnTime) {
            this.id = id;
            this.position = position;
            this.camp = camp;
            this.respawnTime = respawnTime;
            
            // 根据ID设置怪物类型
            this.monsterTypeId = getMonsterTypeIdBySpawnPointId(id);
            this.nextSpawnTime = System.currentTimeMillis() + respawnTime;
        }
        
        /**
         * 根据出生点ID获取怪物类型ID
         */
        private int getMonsterTypeIdBySpawnPointId(int spawnPointId) {
            // 这里应该从配置中读取
            switch (spawnPointId) {
                case 1:
                case 2:
                case 3:
                case 4:
                    return 1001; // 普通野怪
                case 5:
                case 6:
                    return 1002; // 红Buff
                case 7:
                case 8:
                    return 1003; // 蓝Buff
                case 9:
                    return 1004; // 大龙
                case 10:
                    return 1005; // 主宰
                default:
                    return 1001;
            }
        }
        
        /**
         * 更新下次出生时间
         */
        public void updateNextSpawnTime(long currentTime) {
            // 添加随机偏移，避免所有怪物同时刷新
            long randomOffset = ThreadLocalRandom.current().nextLong(0, (long) (respawnTime * 0.2));
            this.nextSpawnTime = currentTime + respawnTime + randomOffset;
        }
        
        // Getters
        public int getId() {
            return id;
        }
        
        public int getMonsterTypeId() {
            return monsterTypeId;
        }
        
        public Vector3D getPosition() {
            return position;
        }
        
        public UnitCamp getCamp() {
            return camp;
        }
        
        public long getRespawnTime() {
            return respawnTime;
        }
        
        public long getNextSpawnTime() {
            return nextSpawnTime;
        }
        
        public void setNextSpawnTime(long nextSpawnTime) {
            this.nextSpawnTime = nextSpawnTime;
        }
    }
}
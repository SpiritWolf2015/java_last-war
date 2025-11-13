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
 * èææªç©åºçç®¡çå?
 * å¯¹åºC++ä¸­çCSSVMBornMgr
 */
public class VMBornManager {
    private static final Logger logger = LoggerFactory.getLogger(VMBornManager.class);
    
    private final Battle battle;
    private final BattleManager battleManager;
    
    // æªç©åºçç¹éç½?
    private final Map<Integer, SpawnPoint> spawnPoints = new ConcurrentHashMap<>();
    
    // å½åå·²åºççæªç©
    private final Map<Long, NPC> spawnedMonsters = new ConcurrentHashMap<>();
    
    // ä¸ä¸æ¬¡åºçæ¶é?
    private long nextSpawnTime = 0;
    
    public VMBornManager(Battle battle, BattleManager battleManager) {
        this.battle = battle;
        this.battleManager = battleManager;
        initializeSpawnPoints();
    }
    
    /**
     * åå§ååºçç¹
     */
    private void initializeSpawnPoints() {
        // è¿éåºè¯¥ä»éç½®æä»¶å è½½åºçç¹
        // ä¸ºäºç®åï¼æä»¬ç´æ¥åå»ºä¸äºåºçç¹
        
        // éåºæªç©åºçç?
        spawnPoints.put(1, new SpawnPoint(1, new Vector3D(200, 0, 200), UnitCamp.NEUTRAL, 10000)); // 10ç§å·æ?
        spawnPoints.put(2, new SpawnPoint(2, new Vector3D(800, 0, 200), UnitCamp.NEUTRAL, 10000));
        spawnPoints.put(3, new SpawnPoint(3, new Vector3D(200, 0, 800), UnitCamp.NEUTRAL, 10000));
        spawnPoints.put(4, new SpawnPoint(4, new Vector3D(800, 0, 800), UnitCamp.NEUTRAL, 10000));
        
        // çº¢èBuffåºçç?
        spawnPoints.put(5, new SpawnPoint(5, new Vector3D(150, 0, 150), UnitCamp.NEUTRAL, 120000)); // 2åéå·æ°
        spawnPoints.put(6, new SpawnPoint(6, new Vector3D(850, 0, 150), UnitCamp.NEUTRAL, 120000));
        spawnPoints.put(7, new SpawnPoint(7, new Vector3D(150, 0, 850), UnitCamp.NEUTRAL, 120000));
        spawnPoints.put(8, new SpawnPoint(8, new Vector3D(850, 0, 850), UnitCamp.NEUTRAL, 120000));
        
        // å¤§é¾åä¸»å®°åºçç¹
        spawnPoints.put(9, new SpawnPoint(9, new Vector3D(500, 0, 300), UnitCamp.NEUTRAL, 300000)); // 5åéå·æ°
        spawnPoints.put(10, new SpawnPoint(10, new Vector3D(500, 0, 700), UnitCamp.NEUTRAL, 300000));
        
        // åå§åä¸æ¬¡åºçæ¶é?
        nextSpawnTime = System.currentTimeMillis() + 30000; // 30ç§åå¼å§ç¬¬ä¸æ¬¡å·æ?
    }
    
    /**
     * æ´æ°æªç©åºç
     */
    public void update(long currentTime) {
        // æ£æ¥æ¯å¦å°äºåºçæ¶é?
        if (currentTime >= nextSpawnTime) {
            // å¤çææåºçç¹
            spawnPoints.values().forEach(spawnPoint -> {
                if (currentTime >= spawnPoint.getNextSpawnTime()) {
                    spawnMonster(spawnPoint);
                }
            });
            
            // è®¾ç½®ä¸æ¬¡æ£æ¥æ¶é?
            nextSpawnTime = currentTime + 5000; // 5ç§ååæ¬¡æ£æ?
        }
        
        // æ¸çå·²æ­»äº¡çæªç©
        cleanupDeadMonsters();
    }
    
    /**
     * å¨æå®åºçç¹çææªç©
     */
    private void spawnMonster(SpawnPoint spawnPoint) {
        // æ£æ¥è¯¥ä½ç½®æ¯å¦å·²ææªç©
        if (isMonsterAtPosition(spawnPoint.getPosition())) {
            return;
        }
        
        // åå»ºæªç©
        long monsterGuid = battleManager.generateObjectId();
        NPC monster = new NPC(monsterGuid, spawnPoint.getCamp(), spawnPoint.getMonsterTypeId(), 
                            0, battle, battleManager);
        
        // è®¾ç½®ä½ç½®
        monster.setPosition(spawnPoint.getPosition());
        
        // æ·»å å°æå?
        battle.addGameObject(monster);
        spawnedMonsters.put(monsterGuid, monster);
        
        // æ´æ°åºçç¹ä¸æ¬¡å·æ°æ¶é?
        spawnPoint.updateNextSpawnTime(System.currentTimeMillis());
        
        logger.info("Spawned monster: guid={}, typeId={}, position={}", 
                   monsterGuid, spawnPoint.getMonsterTypeId(), spawnPoint.getPosition());
    }
    
    /**
     * æ£æ¥æå®ä½ç½®æ¯å¦å·²ææªç©
     */
    private boolean isMonsterAtPosition(Vector3D position) {
        for (NPC monster : spawnedMonsters.values()) {
            if (monster.isDead()) {
                continue;
            }
            
            // å¦æè·ç¦»å¾è¿ï¼è®¤ä¸ºå·²ææªç©
            if (monster.getPosition().distanceTo(position) < 100) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * æ¸çå·²æ­»äº¡çæªç©
     */
    private void cleanupDeadMonsters() {
        spawnedMonsters.values().removeIf(monster -> {
            if (monster.isDead()) {
                // ä»æåºä¸­ç§»é¤
                battle.removeGameObject(monster.getGuid());
                logger.info("Removed dead monster: guid={}", monster.getGuid());
                return true;
            }
            return false;
        });
    }
    
    /**
     * éç½®ææåºçç¹
     */
    public void resetSpawnPoints() {
        long currentTime = System.currentTimeMillis();
        spawnPoints.values().forEach(spawnPoint -> {
            spawnPoint.setNextSpawnTime(currentTime + spawnPoint.getRespawnTime());
        });
    }
    
    /**
     * åºçç¹åé¨ç±»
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
            
            // æ ¹æ®IDè®¾ç½®æªç©ç±»å
            this.monsterTypeId = getMonsterTypeIdBySpawnPointId(id);
            this.nextSpawnTime = System.currentTimeMillis() + respawnTime;
        }
        
        /**
         * æ ¹æ®åºçç¹IDè·åæªç©ç±»åID
         */
        private int getMonsterTypeIdBySpawnPointId(int spawnPointId) {
            // è¿éåºè¯¥ä»éç½®ä¸­è¯»å
            switch (spawnPointId) {
                case 1:
                case 2:
                case 3:
                case 4:
                    return 1001; // æ®ééæ?
                case 5:
                case 6:
                    return 1002; // çº¢Buff
                case 7:
                case 8:
                    return 1003; // èBuff
                case 9:
                    return 1004; // å¤§é¾
                case 10:
                    return 1005; // ä¸»å®°
                default:
                    return 1001;
            }
        }
        
        /**
         * æ´æ°ä¸æ¬¡åºçæ¶é´
         */
        public void updateNextSpawnTime(long currentTime) {
            // æ·»å éæºåç§»ï¼é¿åæææªç©åæ¶å·æ°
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

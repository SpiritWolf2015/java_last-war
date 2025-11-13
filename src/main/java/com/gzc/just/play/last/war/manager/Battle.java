package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.constants.BattleState;
import com.gzc.just.play.last.war.constants.BattleType;
import com.gzc.just.play.last.war.constants.GameConstants;
import com.gzc.just.play.last.war.game.*;
import com.gzc.just.play.last.war.model.BattleUserInfo;
import com.gzc.just.play.last.war.model.BattleResult;
import com.gzc.just.play.last.war.model.User;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * ææç±?
 * å¯¹åºC++ä¸­çCSSBattle
 */
public class Battle {
    private static final Logger logger = LoggerFactory.getLogger(Battle.class);
    
    private final BattleManager battleManager;
    private final long battleId;
    private final BattleType battleType;
    private final int mapId;
    
    // ææç¶æ?
    private volatile BattleState currentState = BattleState.SELECT_HERO;
    private volatile boolean canRushNpc = false;
    private volatile boolean running = true;
    private volatile boolean firstBlood = true;
    private volatile boolean aced = false;
    
    // åç§æ¸¸æç¨å°çæ¶é?
    private long battleStateTime; // æåºå½åç¶æå¼å§æ¶é?
    private long battlePlayTime; // æåºæ´ä¸ªçæ¸¸ææ¶é?
    private long lastCheckPlayTimeout;
    private long battleFinishProtectTime;
    private long battleRushNpcTime;
    
    // ææä¿¡æ¯
    private final BattleUserInfo[] battleUserInfos = new BattleUserInfo[GameConstants.MAX_USERS_IN_BATTLE];
    private int battleHeroCount = 0; // æ¬æ¬¡æææ¥æçè±éæ°é?éai)
    
    // æ¸¸æå¯¹è±¡ç®¡ç
    private final Map<Long, GameUnit> gameObjectMap = new ConcurrentHashMap<>();
    private GameUnit[] gameObjectArray; // GameObjectçæ¥è¯¢å¿«è¡?
    private int gameObjectCount = 0;
    private int gameObjectCountMax = 0;
    
    // åç§ç®¡çå?
    private final EffectManager effectManager;
    private final PassiveSkillManager passiveSkillManager;
    private final SightManager sightManager;
    private final MoveManager moveManager;
    private final VMBornManager vmBornManager;
    
    // éæºæ°çæå¨
    private final Random random;
    
    // å»¶è¿åéæ¶æ¯éå?
    private final List<DelaySendMessage> delayMessages = new ArrayList<>();
    
    public Battle(BattleManager battleManager, BattleType type, long battleId, int mapId) {
        this.battleManager = battleManager;
        this.battleType = type;
        this.battleId = battleId;
        this.mapId = mapId;
        
        // åå§åç®¡çå¨
        this.effectManager = new EffectManager(battleManager, this);
        this.passiveSkillManager = new PassiveSkillManager(battleManager);
        this.sightManager = new SightManager(this);
        this.moveManager = new MoveManager(this);
        this.vmBornManager = new VMBornManager(this, battleManager);
        
        // åå§åéæºæ°çæå?
        this.random = ThreadLocalRandom.current();
        
        // åå§åæ¶é?
        long currentTime = System.currentTimeMillis();
        this.battleStateTime = currentTime;
        this.lastCheckPlayTimeout = currentTime;
        
        // åå§åæ¸¸æå¯¹è±¡æ°ç»?
        this.gameObjectCountMax = 1000; // é»è®¤æå¤?000ä¸ªæ¸¸æå¯¹è±?
        this.gameObjectArray = new GameUnit[gameObjectCountMax];
        
        // åå§åç¨æ·ä¿¡æ¯æ°ç»?
        for (int i = 0; i < battleUserInfos.length; i++) {
            battleUserInfos[i] = new BattleUserInfo();
        }
        
        logger.info("Created battle: id={}, type={}, mapId={}", battleId, type, mapId);
    }
    
    /**
     * å¯å¨ææ - å¨èæçº¿ç¨ä¸­è¿è¡
     */
    public void start() {
        logger.info("Starting battle: id={}", battleId);
        
        long lastTick = System.currentTimeMillis();
        while (running) {
            long currentTime = System.currentTimeMillis();
            long deltaTime = currentTime - lastTick;
            lastTick = currentTime;
            
            try {
                update(currentTime, deltaTime);
                Thread.sleep(GameConstants.BATTLE_TICK_INTERVAL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                logger.error("Battle update error: battleId={}", battleId, e);
            }
        }
        
        logger.info("Battle ended: id={}", battleId);
    }
    
    /**
     * åæ­¢ææ
     */
    public void stop() {
        running = false;
        kickoutAllUsers();
        clearAllGameObjects();
    }
    
    /**
     * ææä¸»å¾ªç?
     */
    public void update(long currentTime, long deltaTime) {
        // æ´æ°å»¶è¿æ¶æ¯
        updateDelayMessages(currentTime);
        
        switch (currentState) {
            case SELECT_HERO:
                updateHeroSelection(currentTime);
                break;
            case SELECT_RUNE:
                updateRuneSelection(currentTime);
                break;
            case LOADING:
                updateLoading(currentTime);
                break;
            case PLAYING:
                updateGameplay(currentTime, deltaTime);
                break;
            case FINISHED:
                running = false;
                break;
        }
    }
    
    /**
     * æ´æ°éè±éé¶æ®?
     */
    private void updateHeroSelection(long currentTime) {
        // æ£æ¥éè±éè¶æ?
        if (currentTime - battleStateTime >= GameConstants.SELECT_HERO_TIME) {
            // å¤çè¶æ¶é»è¾
            processHeroSelectionTimeout();
            // è¿å¥ä¸ä¸é¶æ®µ
            changeState(BattleState.SELECT_RUNE);
        }
    }
    
    /**
     * æ´æ°éç¬¦æé¶æ®?
     */
    private void updateRuneSelection(long currentTime) {
        // æ£æ¥éç¬¦æè¶æ?
        if (currentTime - battleStateTime >= GameConstants.SELECT_RUNE_TIME) {
            // å¤çè¶æ¶é»è¾
            processRuneSelectionTimeout();
            // è¿å¥ä¸ä¸é¶æ®µ
            changeState(BattleState.LOADING);
        }
    }
    
    /**
     * æ´æ°å è½½é¶æ®µ
     */
    private void updateLoading(long currentTime) {
        // æ£æ¥ææç©å®¶æ¯å¦å è½½å®æ?
        boolean allLoaded = true;
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && !userInfo.isLoadComplete()) {
                allLoaded = false;
                break;
            }
        }
        
        // å¦æææç©å®¶é½å è½½å®ææè¶æ?
        if (allLoaded || currentTime - battleStateTime >= GameConstants.LOAD_TIME) {
            // è¿å¥æ¸¸æé¶æ®µ
            changeState(BattleState.PLAYING);
            initializeGameplay();
        }
    }
    
    /**
     * æ´æ°æ¸¸æé¶æ®µ
     */
    private void updateGameplay(long currentTime, long deltaTime) {
        // æ´æ°æææ¶é´
        battlePlayTime += deltaTime;
        
        // æ´æ°æææ¸¸æå¯¹è±?
        gameObjectMap.values().forEach(unit -> {
            try {
                unit.update(currentTime, deltaTime);
            } catch (Exception e) {
                logger.error("GameUnit update error: guid={}", unit.getGuid(), e);
            }
        });
        
        // æ´æ°åç§ç®¡çå?
        effectManager.update(currentTime, deltaTime);
        passiveSkillManager.update(currentTime, deltaTime);
        sightManager.update(currentTime);
        moveManager.update();
        
        // æ£æ¥æ¸¸æç»ææ¡ä»?
        checkGameEnd();
    }
    
    /**
     * å¤çéè±éè¶æ?
     */
    private void processHeroSelectionTimeout() {
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && !userInfo.isHeroChoosed()) {
                // éæºéæ©è±é
                int randomHeroId = random.nextInt(100) + 1; // åè®¾æ?00ä¸ªè±é?
                userInfo.setHeroTypeId(randomHeroId);
                userInfo.setHeroChoosed(true);
                
                // éç¥å®¢æ·ç«?
                sendHeroSelectedToClient(userInfo);
            }
        }
    }
    
    /**
     * å¤çéç¬¦æè¶æ?
     */
    private void processRuneSelectionTimeout() {
        // å¤çæªéæ©ç¬¦æçç©å®?
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && userInfo.getRunePage() == 0) {
                // ä½¿ç¨é»è®¤ç¬¦æé¡?
                userInfo.setRunePage(1);
                
                // éç¥å®¢æ·ç«?
                sendRunePageSelectedToClient(userInfo);
            }
        }
    }
    
    /**
     * åå§åæ¸¸æç©æ³?
     */
    private void initializeGameplay() {
        // åå»ºè±é
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && userInfo.isHeroChoosed()) {
                createHero(userInfo);
            }
        }
        
        // åå§åè§éç³»ç»?
        sightManager.initialize();
        
        // åå§åç§»å¨ç³»ç»?
        moveManager.initialize();
        
        // åéæ¸¸æå¼å§æ¶æ?
        sendGameStartToAllClients();
    }
    
    /**
     * åå»ºè±é
     */
    private void createHero(BattleUserInfo userInfo) {
        User user = userInfo.getUser();
        int heroTypeId = userInfo.getHeroTypeId();
        
        // åå»ºè±é
        Hero hero = new Hero(user, heroTypeId, this, battleManager);
        
        // è®¾ç½®åå§ä½ç½®
        Vector3D spawnPosition = getSpawnPosition(userInfo.getGroupId());
        hero.setPosition(spawnPosition);
        
        // æ·»å å°æ¸¸æå¯¹è±?
        addGameObject(hero);
        
        // è®¾ç½®å°ç¨æ·ä¿¡æ?
        userInfo.setHero(hero);
        
        // åéè±éåå»ºæ¶æ?
        sendHeroCreateToClient(userInfo, hero);
    }
    
    
    
    /**
     * æ¹åææç¶æ?
     */
    private void changeState(BattleState newState) {
        currentState = newState;
        battleStateTime = System.currentTimeMillis();
        
        logger.info("Battle state changed: battleId={}, newState={}", battleId, newState);
        
        // åéç¶æååæ¶æ?
        sendBattleStateChangeToClient(newState);
    }
    
    /**
     * æ£æ¥æ¸¸æç»ææ¡ä»?
     */
    public void checkGameEnd() {
        boolean team1Win = false;
        boolean team2Win = false;
        
        // æ£æ¥ä¸»åºå°æ¯å¦è¢«æ§æ¯?
        for (GameUnit unit : gameObjectMap.values()) {
            if (unit instanceof NPC) {
                NPC npc = (NPC) unit;
                if (npc.isMainBuilding()) {
                    if (npc.getCamp() == UnitCamp.TEAM_1) {
                        team1Win = true;
                    } else if (npc.getCamp() == UnitCamp.TEAM_2) {
                        team2Win = true;
                    }
                }
            }
        }
        
        // å¦æä¸æ¹çåºå°è¢«æ§æ¯?
        if (team1Win || team2Win) {
            // æ¸¸æç»æ
            changeState(BattleState.FINISHED);
            processGameEnd(team2Win); // å¦æåºå°2è¢«æ§æ¯ï¼åéä¼?è·è
        }
        
        // ä¹å¯ä»¥æå¶ä»èå©æ¡ä»¶ï¼æ¯å¦æéãè¶æ¶ç­
    }
    
    /**
     * å¤çæ¸¸æç»æ
     */
    private void processGameEnd(boolean team1Win) {
        logger.info("Game ended: battleId={}, team1Win={}", battleId, team1Win);
        
        // è®¡ç®ææç»æ
        calculateBattleResults(team1Win);
        
        // åéæ¸¸æç»ææ¶æ?
        sendGameEndToAllClients(team1Win);
        
        // è®¾ç½®ç»æä¿æ¤æ¶é´
        battleFinishProtectTime = System.currentTimeMillis() + 10000; // 10ç§ä¿æ¤æ¶é?
        
        // å»¶è¿ç§»é¤ææ
        addDelayMessage(() -> {
            battleManager.removeBattle(battleId);
        }, 10000);
    }
    
    /**
     * è®¡ç®ææç»æ
     */
    private void calculateBattleResults(boolean team1Win) {
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getHero() != null) {
                Hero hero = userInfo.getHero();
                BattleResult result = userInfo.getBattleResult();
                
                // è®¾ç½®èè´
                boolean isWinner = (team1Win && userInfo.getGroupId() == 1) || 
                                 (!team1Win && userInfo.getGroupId() == 2);
                
                // è®¾ç½®ç­çº§ç­?
                result.setLevel(hero.getLevel());
                
                // åéç»æå°ä¸­å¿æå¡å?
                sendBattleResultToCenterServer(userInfo, isWinner);
            }
        }
    }
    
    /**
     * æ·»å å»¶è¿æ¶æ¯
     */
    public void addDelayMessage(Runnable task, long delayMs) {
        DelaySendMessage msg = new DelaySendMessage();
        msg.task = task;
        msg.executeTime = System.currentTimeMillis() + delayMs;
        delayMessages.add(msg);
    }
    
    /**
     * æ´æ°å»¶è¿æ¶æ¯
     */
    private void updateDelayMessages(long currentTime) {
        Iterator<DelaySendMessage> it = delayMessages.iterator();
        while (it.hasNext()) {
            DelaySendMessage msg = it.next();
            if (currentTime >= msg.executeTime) {
                try {
                    msg.task.run();
                } catch (Exception e) {
                    logger.error("Execute delay message error", e);
                }
                it.remove();
            }
        }
    }
    
    /**
     * æ·»å æ¸¸æå¯¹è±¡
     */
    public void addGameObject(GameUnit unit) {
        if (gameObjectCount < gameObjectCountMax) {
            gameObjectArray[gameObjectCount] = unit;
            unit.setFastArrayId(gameObjectCount);
            gameObjectCount++;
        }
        gameObjectMap.put(unit.getGuid(), unit);
    }
    
    /**
     * ç§»é¤æ¸¸æå¯¹è±¡
     */
    public void removeGameObject(long guid) {
        GameUnit unit = gameObjectMap.remove(guid);
        if (unit != null) {
            // ä»å¿«è¡¨ä¸­ç§»é¤
            if (unit.getFastArrayId() < gameObjectCount) {
                gameObjectArray[unit.getFastArrayId()] = null;
                
                // å°æåä¸ä¸ªåç´ ç§»å¨å°å½åä½ç½®
                if (gameObjectCount > 0) {
                    GameUnit lastUnit = gameObjectArray[gameObjectCount - 1];
                    gameObjectArray[unit.getFastArrayId()] = lastUnit;
                    lastUnit.setFastArrayId(unit.getFastArrayId());
                    gameObjectArray[gameObjectCount - 1] = null;
                    gameObjectCount--;
                }
            }
            
            // æ è®°ä¸ºè¿æ?
            unit.setExpired(true);
        }
    }
    
    /**
     * æ¸é¤æææ¸¸æå¯¹è±?
     */
    private void clearAllGameObjects() {
        gameObjectMap.clear();
        Arrays.fill(gameObjectArray, null);
        gameObjectCount = 0;
    }
    
    /**
     * è¸¢åºææç¨æ?
     */
    private void kickoutAllUsers() {
        for (BattleUserInfo userInfo : battleUserInfos) {
            User user = userInfo.getUser();
            if (user != null) {
                // åéè¸¢åºæ¶æ?
                sendKickOutToClient(user);
                
                // ä»ææä¸­ç§»é¤ç¨æ·
                user.setBattleId(0);
                battleManager.removeUser(user.getGuid());
            }
        }
    }
    
    // åéæ¶æ¯å°å®¢æ·ç«¯çæ¹æ³
    private void sendHeroSelectedToClient(BattleUserInfo userInfo) {
        // å®ç°åéè±ééæ©æ¶æ¯å°å®¢æ·ç«¯
    }
    
    private void sendRunePageSelectedToClient(BattleUserInfo userInfo) {
        // å®ç°åéç¬¦æé¡µéæ©æ¶æ¯å°å®¢æ·ç«¯
    }
    
    private void sendHeroCreateToClient(BattleUserInfo userInfo, Hero hero) {
        // å®ç°åéè±éåå»ºæ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendGameStartToAllClients() {
        // å®ç°åéæ¸¸æå¼å§æ¶æ¯å°ææå®¢æ·ç«¯
    }
    
    private void sendBattleStateChangeToClient(BattleState state) {
        // å®ç°åéææç¶æååæ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendGameEndToAllClients(boolean team1Win) {
        // å®ç°åéæ¸¸æç»ææ¶æ¯å°ææå®¢æ·ç«¯
    }
    
    private void sendBattleResultToCenterServer(BattleUserInfo userInfo, boolean isWinner) {
        // å®ç°åéææç»æå°ä¸­å¿æå¡å?
    }
    
    private void sendKickOutToClient(User user) {
        // å®ç°åéè¸¢åºæ¶æ¯å°å®¢æ·ç«?
    }
    
    // å»¶è¿æ¶æ¯åé¨ç±?
    private static class DelaySendMessage {
        Runnable task;
        long executeTime;
    }
    
    // Getters
    public long getId() {
        return battleId;
    }
    
    public BattleType getType() {
        return battleType;
    }
    
    public int getMapId() {
        return mapId;
    }
    
    public BattleState getCurrentState() {
        return currentState;
    }
    
    public EffectManager getEffectManager() {
        return effectManager;
    }
    
    public PassiveSkillManager getPassiveSkillManager() {
        return passiveSkillManager;
    }
    
    public SightManager getSightManager() {
        return sightManager;
    }
    
    public MoveManager getMoveManager() {
        return moveManager;
    }
    
    public VMBornManager getVMBornManager() {
        return vmBornManager;
    }
    
    public Map<Long, GameUnit> getGameObjectMap() {
        return gameObjectMap;
    }
    
    /**
     * æ ¹æ®ç¨æ·GUIDè·åè±é
     */
    public Hero getHero(long userGuid) {
        // ä»ææä¿¡æ¯ä¸­æ¥æ¾
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo != null && userInfo.getGuid() == userGuid) {
                return userInfo.getHero();
            }
        }
        
        // ä»æ¸¸æå¯¹è±¡ä¸­æ¥æ¾
        GameUnit unit = gameObjectMap.get(userGuid);
        if (unit instanceof Hero) {
            return (Hero) unit;
        }
        
        return null;
    }
    
    /**
     * æ ¹æ®GUIDè·åæ¸¸æåä½
     */
    public GameUnit getGameUnit(long guid) {
        return gameObjectMap.get(guid);
    }
    
    /**
     * æ ¹æ®éµè¥è·åå¤æ´»ç¹ä½ç½?
     */
    public Vector3D getSpawnPosition(int campValue) {
        // æ ¹æ®éµè¥è¿åä¸åçåºçç¹
        switch (campValue) {
            case 1: // èæ¹
                return new Vector3D(100, 0, 100);
            case 2: // çº¢æ¹
                return new Vector3D(900, 0, 900);
            default:
                return new Vector3D(500, 0, 500); // é»è®¤ä¸­ç¹
        }
    }
    
    public BattleUserInfo[] getBattleUserInfos() {
        return battleUserInfos;
    }
    
    public boolean isFirstBlood() {
        return firstBlood;
    }
    
    public void setFirstBlood(boolean firstBlood) {
        this.firstBlood = firstBlood;
    }
    
    public boolean isAced() {
        return aced;
    }
    
    public void setAced(boolean aced) {
        this.aced = aced;
    }
}

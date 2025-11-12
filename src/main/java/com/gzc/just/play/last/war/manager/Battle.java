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
 * 战斗类
 * 对应C++中的CSSBattle
 */
public class Battle {
    private static final Logger logger = LoggerFactory.getLogger(Battle.class);
    
    private final BattleManager battleManager;
    private final long battleId;
    private final BattleType battleType;
    private final int mapId;
    
    // 战斗状态
    private volatile BattleState currentState = BattleState.SELECT_HERO;
    private volatile boolean canRushNpc = false;
    private volatile boolean running = true;
    private volatile boolean firstBlood = true;
    private volatile boolean aced = false;
    
    // 各种游戏用到的时间
    private long battleStateTime; // 战场当前状态开始时间
    private long battlePlayTime; // 战场整个的游戏时间
    private long lastCheckPlayTimeout;
    private long battleFinishProtectTime;
    private long battleRushNpcTime;
    
    // 战斗信息
    private final BattleUserInfo[] battleUserInfos = new BattleUserInfo[GameConstants.MAX_USERS_IN_BATTLE];
    private int battleHeroCount = 0; // 本次战斗拥有的英雄数量(非ai)
    
    // 游戏对象管理
    private final Map<Long, GameUnit> gameObjectMap = new ConcurrentHashMap<>();
    private GameUnit[] gameObjectArray; // GameObject的查询快表
    private int gameObjectCount = 0;
    private int gameObjectCountMax = 0;
    
    // 各种管理器
    private final EffectManager effectManager;
    private final PassiveSkillManager passiveSkillManager;
    private final SightManager sightManager;
    private final MoveManager moveManager;
    private final VMBornManager vmBornManager;
    
    // 随机数生成器
    private final Random random;
    
    // 延迟发送消息队列
    private final List<DelaySendMessage> delayMessages = new ArrayList<>();
    
    public Battle(BattleManager battleManager, BattleType type, long battleId, int mapId) {
        this.battleManager = battleManager;
        this.battleType = type;
        this.battleId = battleId;
        this.mapId = mapId;
        
        // 初始化管理器
        this.effectManager = new EffectManager(battleManager, this);
        this.passiveSkillManager = new PassiveSkillManager(battleManager);
        this.sightManager = new SightManager(this);
        this.moveManager = new MoveManager(this);
        this.vmBornManager = new VMBornManager(this, battleManager);
        
        // 初始化随机数生成器
        this.random = ThreadLocalRandom.current();
        
        // 初始化时间
        long currentTime = System.currentTimeMillis();
        this.battleStateTime = currentTime;
        this.lastCheckPlayTimeout = currentTime;
        
        // 初始化游戏对象数组
        this.gameObjectCountMax = 1000; // 默认最大1000个游戏对象
        this.gameObjectArray = new GameUnit[gameObjectCountMax];
        
        // 初始化用户信息数组
        for (int i = 0; i < battleUserInfos.length; i++) {
            battleUserInfos[i] = new BattleUserInfo();
        }
        
        logger.info("Created battle: id={}, type={}, mapId={}", battleId, type, mapId);
    }
    
    /**
     * 启动战斗 - 在虚拟线程中运行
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
     * 停止战斗
     */
    public void stop() {
        running = false;
        kickoutAllUsers();
        clearAllGameObjects();
    }
    
    /**
     * 战斗主循环
     */
    public void update(long currentTime, long deltaTime) {
        // 更新延迟消息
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
     * 更新选英雄阶段
     */
    private void updateHeroSelection(long currentTime) {
        // 检查选英雄超时
        if (currentTime - battleStateTime >= GameConstants.SELECT_HERO_TIME) {
            // 处理超时逻辑
            processHeroSelectionTimeout();
            // 进入下一阶段
            changeState(BattleState.SELECT_RUNE);
        }
    }
    
    /**
     * 更新选符文阶段
     */
    private void updateRuneSelection(long currentTime) {
        // 检查选符文超时
        if (currentTime - battleStateTime >= GameConstants.SELECT_RUNE_TIME) {
            // 处理超时逻辑
            processRuneSelectionTimeout();
            // 进入下一阶段
            changeState(BattleState.LOADING);
        }
    }
    
    /**
     * 更新加载阶段
     */
    private void updateLoading(long currentTime) {
        // 检查所有玩家是否加载完成
        boolean allLoaded = true;
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && !userInfo.isLoadComplete()) {
                allLoaded = false;
                break;
            }
        }
        
        // 如果所有玩家都加载完成或超时
        if (allLoaded || currentTime - battleStateTime >= GameConstants.LOAD_TIME) {
            // 进入游戏阶段
            changeState(BattleState.PLAYING);
            initializeGameplay();
        }
    }
    
    /**
     * 更新游戏阶段
     */
    private void updateGameplay(long currentTime, long deltaTime) {
        // 更新战斗时间
        battlePlayTime += deltaTime;
        
        // 更新所有游戏对象
        gameObjectMap.values().forEach(unit -> {
            try {
                unit.update(currentTime, deltaTime);
            } catch (Exception e) {
                logger.error("GameUnit update error: guid={}", unit.getGuid(), e);
            }
        });
        
        // 更新各种管理器
        effectManager.update(currentTime, deltaTime);
        passiveSkillManager.update(currentTime, deltaTime);
        sightManager.update(currentTime);
        moveManager.update();
        
        // 检查游戏结束条件
        checkGameEnd();
    }
    
    /**
     * 处理选英雄超时
     */
    private void processHeroSelectionTimeout() {
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && !userInfo.isHeroChoosed()) {
                // 随机选择英雄
                int randomHeroId = random.nextInt(100) + 1; // 假设有100个英雄
                userInfo.setHeroTypeId(randomHeroId);
                userInfo.setHeroChoosed(true);
                
                // 通知客户端
                sendHeroSelectedToClient(userInfo);
            }
        }
    }
    
    /**
     * 处理选符文超时
     */
    private void processRuneSelectionTimeout() {
        // 处理未选择符文的玩家
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && userInfo.getRunePage() == 0) {
                // 使用默认符文页
                userInfo.setRunePage(1);
                
                // 通知客户端
                sendRunePageSelectedToClient(userInfo);
            }
        }
    }
    
    /**
     * 初始化游戏玩法
     */
    private void initializeGameplay() {
        // 创建英雄
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getUser() != null && userInfo.isHeroChoosed()) {
                createHero(userInfo);
            }
        }
        
        // 初始化视野系统
        sightManager.initialize();
        
        // 初始化移动系统
        moveManager.initialize();
        
        // 发送游戏开始消息
        sendGameStartToAllClients();
    }
    
    /**
     * 创建英雄
     */
    private void createHero(BattleUserInfo userInfo) {
        User user = userInfo.getUser();
        int heroTypeId = userInfo.getHeroTypeId();
        
        // 创建英雄
        Hero hero = new Hero(user, heroTypeId, this, battleManager);
        
        // 设置初始位置
        Vector3D spawnPosition = getSpawnPosition(userInfo.getGroupId());
        hero.setPosition(spawnPosition);
        
        // 添加到游戏对象
        addGameObject(hero);
        
        // 设置到用户信息
        userInfo.setHero(hero);
        
        // 发送英雄创建消息
        sendHeroCreateToClient(userInfo, hero);
    }
    
    
    
    /**
     * 改变战斗状态
     */
    private void changeState(BattleState newState) {
        currentState = newState;
        battleStateTime = System.currentTimeMillis();
        
        logger.info("Battle state changed: battleId={}, newState={}", battleId, newState);
        
        // 发送状态变化消息
        sendBattleStateChangeToClient(newState);
    }
    
    /**
     * 检查游戏结束条件
     */
    public void checkGameEnd() {
        boolean team1Win = false;
        boolean team2Win = false;
        
        // 检查主基地是否被摧毁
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
        
        // 如果一方的基地被摧毁
        if (team1Win || team2Win) {
            // 游戏结束
            changeState(BattleState.FINISHED);
            processGameEnd(team2Win); // 如果基地2被摧毁，则队伍1获胜
        }
        
        // 也可以有其他胜利条件，比如投降、超时等
    }
    
    /**
     * 处理游戏结束
     */
    private void processGameEnd(boolean team1Win) {
        logger.info("Game ended: battleId={}, team1Win={}", battleId, team1Win);
        
        // 计算战斗结果
        calculateBattleResults(team1Win);
        
        // 发送游戏结束消息
        sendGameEndToAllClients(team1Win);
        
        // 设置结束保护时间
        battleFinishProtectTime = System.currentTimeMillis() + 10000; // 10秒保护时间
        
        // 延迟移除战斗
        addDelayMessage(() -> {
            battleManager.removeBattle(battleId);
        }, 10000);
    }
    
    /**
     * 计算战斗结果
     */
    private void calculateBattleResults(boolean team1Win) {
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo.getHero() != null) {
                Hero hero = userInfo.getHero();
                BattleResult result = userInfo.getBattleResult();
                
                // 设置胜负
                boolean isWinner = (team1Win && userInfo.getGroupId() == 1) || 
                                 (!team1Win && userInfo.getGroupId() == 2);
                
                // 设置等级等
                result.setLevel(hero.getLevel());
                
                // 发送结果到中心服务器
                sendBattleResultToCenterServer(userInfo, isWinner);
            }
        }
    }
    
    /**
     * 添加延迟消息
     */
    public void addDelayMessage(Runnable task, long delayMs) {
        DelaySendMessage msg = new DelaySendMessage();
        msg.task = task;
        msg.executeTime = System.currentTimeMillis() + delayMs;
        delayMessages.add(msg);
    }
    
    /**
     * 更新延迟消息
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
     * 添加游戏对象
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
     * 移除游戏对象
     */
    public void removeGameObject(long guid) {
        GameUnit unit = gameObjectMap.remove(guid);
        if (unit != null) {
            // 从快表中移除
            if (unit.getFastArrayId() < gameObjectCount) {
                gameObjectArray[unit.getFastArrayId()] = null;
                
                // 将最后一个元素移动到当前位置
                if (gameObjectCount > 0) {
                    GameUnit lastUnit = gameObjectArray[gameObjectCount - 1];
                    gameObjectArray[unit.getFastArrayId()] = lastUnit;
                    lastUnit.setFastArrayId(unit.getFastArrayId());
                    gameObjectArray[gameObjectCount - 1] = null;
                    gameObjectCount--;
                }
            }
            
            // 标记为过期
            unit.setExpired(true);
        }
    }
    
    /**
     * 清除所有游戏对象
     */
    private void clearAllGameObjects() {
        gameObjectMap.clear();
        Arrays.fill(gameObjectArray, null);
        gameObjectCount = 0;
    }
    
    /**
     * 踢出所有用户
     */
    private void kickoutAllUsers() {
        for (BattleUserInfo userInfo : battleUserInfos) {
            User user = userInfo.getUser();
            if (user != null) {
                // 发送踢出消息
                sendKickOutToClient(user);
                
                // 从战斗中移除用户
                user.setBattleId(0);
                battleManager.removeUser(user.getGuid());
            }
        }
    }
    
    // 发送消息到客户端的方法
    private void sendHeroSelectedToClient(BattleUserInfo userInfo) {
        // 实现发送英雄选择消息到客户端
    }
    
    private void sendRunePageSelectedToClient(BattleUserInfo userInfo) {
        // 实现发送符文页选择消息到客户端
    }
    
    private void sendHeroCreateToClient(BattleUserInfo userInfo, Hero hero) {
        // 实现发送英雄创建消息到客户端
    }
    
    private void sendGameStartToAllClients() {
        // 实现发送游戏开始消息到所有客户端
    }
    
    private void sendBattleStateChangeToClient(BattleState state) {
        // 实现发送战斗状态变化消息到客户端
    }
    
    private void sendGameEndToAllClients(boolean team1Win) {
        // 实现发送游戏结束消息到所有客户端
    }
    
    private void sendBattleResultToCenterServer(BattleUserInfo userInfo, boolean isWinner) {
        // 实现发送战斗结果到中心服务器
    }
    
    private void sendKickOutToClient(User user) {
        // 实现发送踢出消息到客户端
    }
    
    // 延迟消息内部类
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
     * 根据用户GUID获取英雄
     */
    public Hero getHero(long userGuid) {
        // 从战斗信息中查找
        for (BattleUserInfo userInfo : battleUserInfos) {
            if (userInfo != null && userInfo.getGuid() == userGuid) {
                return userInfo.getHero();
            }
        }
        
        // 从游戏对象中查找
        GameUnit unit = gameObjectMap.get(userGuid);
        if (unit instanceof Hero) {
            return (Hero) unit;
        }
        
        return null;
    }
    
    /**
     * 根据GUID获取游戏单位
     */
    public GameUnit getGameUnit(long guid) {
        return gameObjectMap.get(guid);
    }
    
    /**
     * 根据阵营获取复活点位置
     */
    public Vector3D getSpawnPosition(int campValue) {
        // 根据阵营返回不同的出生点
        switch (campValue) {
            case 1: // 蓝方
                return new Vector3D(100, 0, 100);
            case 2: // 红方
                return new Vector3D(900, 0, 900);
            default:
                return new Vector3D(500, 0, 500); // 默认中点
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
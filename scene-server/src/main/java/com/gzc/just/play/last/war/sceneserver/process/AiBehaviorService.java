package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.ai.AIState;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorConsts;
import com.gzc.just.play.last.war.sceneserver.ai.NpcStrategyType;
import com.gzc.just.play.last.war.sceneserver.ai.robot.BattleAiNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * AI控制器
 *
 * 负责控制NPC的AI行为，包括：
 * - 目标选择和威胁管理
 * - 状态机管理
 * - 行为执行（攻击、移动、技能释放等）
 * - 巡逻逻辑
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class AiBehaviorService implements ProcessService, AiBehaviorAccess {

    /** 纯函数服务 / dao，由构造期传入。 */
    private final ProcessPositionQueryDao processPositionQueryDao;

    /** 单位运行态具名写入窄接口，由构造期传入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** GameUnit 运行态查询窄接口，由构造期传入。 */
    private final ProcessGameUnitQueryAccess processGameUnitQueryDao;

    private final GameUnitQueryAccess gameUnitQueryService;

    private final AiConfigFactory aiConfigFactory;

    private final CampRelationService campRelationService;

    private final NpcAccess npcService;

    private final HeroAutoAttackAccess heroAutoAttackService;

    private static final Logger LOGGER = LoggerFactory.getLogger(AiBehaviorService.class);

    // 基本属性
    private final GameUnit owner;

    private AIConfig config;

    private final NpcStrategyType npcStrategyType;

    // 状态管理
    private AIState currentState;

    private long stateStartTime;

    // 目标和威胁管理
    private GameUnit currentTarget;

    private final Set<GameUnit> enemiesInRange = new HashSet<>();

    private final Map<GameUnit, Float> threatTable = new HashMap<>();

    // 行为控制
    private long lastActionTime;

    private long lastSkillTime;

    private long lastMoveTime;

    // 巡逻相关（战斗平面使用 X/Z）
    private float patrolCenterX, patrolCenterZ;

    private float patrolRadius;

    private boolean isPatrolling;

    // Soldier/Wild 长尾语义补齐
    private int soldierPathIndex;

    private boolean soldierHasReturnTarget;

    private float soldierReturnTargetX, soldierReturnTargetZ;

    private float combatAnchorX, combatAnchorZ;

    public AiBehaviorService(GameUnit owner,
        AIConfig config,
        BattleAiNodeDeps deps,
        ProcessGameUnitQueryAccess processGameUnitQueryDao, GameUnitWriteAccess gameUnitWriteAccess,
        ProcessPositionQueryDao processPositionQueryDao) {
        this.processPositionQueryDao = processPositionQueryDao;
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.aiConfigFactory = deps.getAiConfigFactory();
        this.campRelationService = deps.getCampRelationService();
        this.npcService = deps.getNpcService();
        this.heroAutoAttackService = deps.getHeroAutoAttackService();
        this.owner = owner;
        this.config = config != null ? config : aiConfigFactory.createDefault();
        this.npcStrategyType = resolveNpcStrategyType(owner);
        this.currentState = AIState.IDLE;
        this.stateStartTime = System.currentTimeMillis();
        this.lastActionTime = 0;
        this.lastSkillTime = 0;
        this.lastMoveTime = 0;

        // 设置巡逻中心点为当前位置（战斗平面：X/Z）
        this.patrolCenterX = owner != null ? (float) processGameUnitQueryDao.queryPosX(owner) : 0f;
        this.patrolCenterZ = owner != null ? (float) processGameUnitQueryDao.queryPosZ(owner) : 0f;
        this.patrolRadius = this.config.getPatrolRadius();
        this.isPatrolling = false;
        this.soldierPathIndex = 0;
        this.soldierHasReturnTarget = false;
        this.soldierReturnTargetX = this.patrolCenterX;
        this.soldierReturnTargetZ = this.patrolCenterZ;
        this.combatAnchorX = this.patrolCenterX;
        this.combatAnchorZ = this.patrolCenterZ;
    }

    private NpcStrategyType resolveNpcStrategyType(GameUnit owner) {
        if (!(owner instanceof NPC npc)) {
            return NpcStrategyType.DEFAULT;
        }
        NpcAiKind kind = gameUnitQueryService.getBehaviorAccess(npc).resolveAiKind(npc);
        if (kind == NpcAiKind.SOLDIER) {
            return NpcStrategyType.SOLDIER;
        }
        if (kind == NpcAiKind.WILD) {
            return NpcStrategyType.WILD;
        }
        if (kind == NpcAiKind.BUILDING) {
            return NpcStrategyType.BUILDING;
        }
        return NpcStrategyType.DEFAULT;
    }

    /**
     * AI心跳更新
     */
    public void heartBeat(long currentTime, int tickSpan) {
        if (processGameUnitQueryDao.queryDead(owner)) {
            return;
        }

        // 更新敌人列表
        updateEnemiesInRange();

        // 更新威胁表
        updateThreatTable();

        // 选择目标
        selectTarget();

        // 状态机处理
        processStateMachine(currentTime);

        // 执行行为
        executeAction(currentTime);
    }

    /**
     * 更新范围内的敌人
     */
    private void updateEnemiesInRange() {
        enemiesInRange.clear();

        if (owner == null || processGameUnitQueryDao.queryDead(owner)) {
            return;
        }

        // 对齐 C++：AI 的“敌人列表”来自同一战斗容器内的单位集合（而不是全局单例）。
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(owner);
        if (session == null) {
            return;
        }

        var units = session.getAllUnits();
        if (units == null || units.isEmpty()) {
            return;
        }

        double ox = processGameUnitQueryDao.queryPosX(owner);
        double oz = processGameUnitQueryDao.queryPosZ(owner);

        float range = Math.max(0f, config.getDetectionRange());
        double r2 = (double) range * (double) range;

        for (GameUnit unit : units) {
            if (unit == null || unit == owner || processGameUnitQueryDao.queryDead(unit)) {
                continue;
            }

            if (!campRelationService.isEnemy(processGameUnitQueryDao.queryCamp(owner),
                processGameUnitQueryDao.queryCamp(unit))) {
                continue;
            }

            if (shouldIgnoreEnemyForStrategy(unit)) {
                continue;
            }

            double dx = processGameUnitQueryDao.queryPosX(unit) - ox;

            double dz = processGameUnitQueryDao.queryPosZ(unit) - oz;
            double d2 = dx * dx + dz * dz;
            if (d2 <= r2) {
                enemiesInRange.add(unit);
            }
        }
    }

    /**
     * 更新威胁表
     */
    private void updateThreatTable() {
        // 清理失效/不再允许被当前策略锁定的目标。
        for (GameUnit enemy : new ArrayList<>(threatTable.keySet())) {
            if (enemy == null || processGameUnitQueryDao.queryDead(enemy) || shouldIgnoreEnemyForStrategy(enemy)) {
                threatTable.remove(enemy);
            }
        }

        // C++ NPC 选敌更接近“轻量优先级 + 距离”，而不是永久累积的完整 threat table。
        // 因此这里的衰减语义收口为：
        // 1) 仍在视野/检测圈内的目标，至少保留一个可选基线；
        // 2) 已离场的旧目标自然衰减，直至被清表。
        for (GameUnit enemy : enemiesInRange) {
            float baselineThreat = calculateInitialThreat(enemy);
            float currentThreat = threatTable.getOrDefault(enemy, 0f);
            threatTable.put(enemy, Math.max(currentThreat, baselineThreat));
        }

        Iterator<Map.Entry<GameUnit, Float>> iterator = threatTable.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<GameUnit, Float> entry = iterator.next();
            GameUnit enemy = entry.getKey();
            float currentThreat = Math.max(0f, entry.getValue());

            if (enemiesInRange.contains(enemy)) {
                float baselineThreat = calculateInitialThreat(enemy);
                entry.setValue(Math.max(currentThreat, baselineThreat));
                continue;
            }

            float decayedThreat = currentThreat * config.getThreatDecayRate();
            if (decayedThreat <= AiBehaviorConsts.MIN_THREAT_EPSILON) {
                iterator.remove();
            } else {
                entry.setValue(decayedThreat);
            }
        }
    }

    /**
     * 计算初始威胁值
     */
    private float calculateInitialThreat(GameUnit enemy) {
        float threat = 1.0f;

        // 根据距离调整威胁值
        float distance = getDistance(owner, enemy);
        if (distance > 0) {
            threat *= (config.getDetectionRange() / distance);
        }

        // 根据敌人属性调整威胁值
        threat *=
            (processGameUnitQueryDao.queryCurrentHealth(enemy) / (float) processGameUnitQueryDao.queryMaxHealth(enemy));
        threat *= (processGameUnitQueryDao.queryPhysicalAttack(enemy) / 100.0f);

        return threat;
    }

    /**
     * 选择目标
     */
    private void selectTarget() {
        if (npcStrategyType == NpcStrategyType.WILD) {
            selectWildTarget();
            return;
        }

        GameUnit bestTarget = null;
        float highestThreat = Float.NEGATIVE_INFINITY;

        // 从威胁表中选择威胁值最高的目标
        //
        // 对齐 C++：
        // - 允许追击时：用 chaseRange 作为“可锁定的最远距离”（形成追击闭环）
        // - 禁止追击时：只能锁定 attackRange 内的目标（避免站桩怪去追远处目标）
        float maxLockRange = config.isCanChase() ? config.getChaseRange() : config.getAttackRange();

        for (Map.Entry<GameUnit, Float> entry : threatTable.entrySet()) {
            GameUnit enemy = entry.getKey();
            float threat = entry.getValue();

            if (threat > highestThreat
                && enemy != null
                && !processGameUnitQueryDao.queryDead(enemy)
                && !shouldIgnoreEnemyForStrategy(enemy)
                && (config.isCanChase() ? getDistance(owner, enemy) <= maxLockRange
                    : isInAttackRange(enemy, getDistance(owner, enemy)))) {
                highestThreat = threat;
                bestTarget = enemy;
            }
        }

        // 如果当前目标已死亡、超出范围或不符合策略过滤，清除目标
        if (currentTarget != null
            && (processGameUnitQueryDao.queryDead(currentTarget)
                || (config.isCanChase() ? getDistance(owner, currentTarget) > maxLockRange
                    : !isInAttackRange(currentTarget, getDistance(owner, currentTarget)))
                || shouldIgnoreEnemyForStrategy(currentTarget))) {
            currentTarget = null;
        }

        // 设置新目标
        if (bestTarget != null && bestTarget != currentTarget) {
            currentTarget = bestTarget;
            LOGGER.debug("AI id={} selected new target: targetId={}", processGameUnitQueryDao.queryObjectId(owner),
                processGameUnitQueryDao.queryObjectId(currentTarget));
        }
    }

    private void selectWildTarget() {
        if (currentState == AIState.RETURN) {
            clearCombatIntent(true);
            return;
        }
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(owner);
        long enemyGuid = processGameUnitQueryDao.queryCurrentEnemyObjGuid(owner);
        if (session == null || enemyGuid <= 0) {
            currentTarget = null;
            return;
        }

        GameUnit candidate = session.getUnit(enemyGuid);
        if (candidate == null
            || processGameUnitQueryDao.queryDead(candidate)
            || !campRelationService.isEnemy(processGameUnitQueryDao.queryCamp(owner),
                processGameUnitQueryDao.queryCamp(candidate))
            || !gameUnitQueryService.isHero(candidate)) {
            gameUnitWriteAccess.setCurrentEnemyObjGuid(owner, 0);
            currentTarget = null;
            return;
        }

        currentTarget = candidate;
    }

    /**
     * 状态机处理
     */
    private void processStateMachine(long currentTime) {
        if (processGameUnitQueryDao.queryDead(owner)) {
            if (currentState != AIState.DEAD) {
                changeState(AIState.DEAD, currentTime);
            }
            return;
        }

        if (processGameUnitQueryDao.queryStunned(owner)) {
            if (currentState != AIState.STUNNED) {
                changeState(AIState.STUNNED, currentTime);
            }
            return;
        }

        if (gameUnitQueryService.isCasting(owner)) {
            if (currentState != AIState.CASTING) {
                changeState(AIState.CASTING, currentTime);
            }
            return;
        }

        AIState evaluateState = currentState;
        if (evaluateState == AIState.CASTING || evaluateState == AIState.STUNNED || evaluateState == AIState.DEAD) {
            if (currentTarget != null) {
                evaluateState = AIState.COMBAT;
            } else if (shouldReturnToAnchorWithoutTarget()) {
                evaluateState = AIState.RETURN;
            } else {
                evaluateState = AIState.IDLE;
            }
        }

        AIState newState = evaluateState;

        if (evaluateState == AIState.IDLE) {
            if (currentTarget != null) {
                newState = AIState.COMBAT;
            } else if (config.isCanPatrol() && !isPatrolling) {
                newState = AIState.PATROL;
            }
        } else if (evaluateState == AIState.PATROL) {
            if (currentTarget != null) {
                newState = AIState.COMBAT;
            } else if (npcStrategyType != NpcStrategyType.SOLDIER && isAtPatrolCenter()) {
                newState = AIState.IDLE;
            }
        } else if (evaluateState == AIState.COMBAT) {
            if (currentTarget == null || processGameUnitQueryDao.queryDead(currentTarget)) {
                newState = shouldReturnAfterCombat() ? AIState.RETURN : AIState.IDLE;
            } else if (shouldReturnFromCombat()) {
                newState = AIState.RETURN;
            }
        } else if (evaluateState == AIState.RETURN) {
            if (currentTarget != null && npcStrategyType != NpcStrategyType.SOLDIER
                && getDistance(owner, currentTarget) <= config.getAttackRange()) {
                newState = AIState.COMBAT;
            } else if (isAtReturnAnchor()) {
                newState = AIState.IDLE;
            }
        } else if (evaluateState == AIState.CHASE) {
            if (currentTarget == null || processGameUnitQueryDao.queryDead(currentTarget)) {
                newState = AIState.RETURN;
            } else if (getDistance(owner, currentTarget) <= config.getAttackRange()) {
                newState = AIState.COMBAT;
            }
        } else if (evaluateState == AIState.FLEEING) {
            // 逃跑状态的处理逻辑
            if (currentTarget == null || getDistance(owner, currentTarget) > config.getChaseRange()) {
                newState = AIState.RETURN;
            }
        }

        if (newState != currentState) {
            changeState(newState, currentTime);
        }
    }

    private boolean shouldIgnoreEnemyForStrategy(GameUnit enemy) {
        if (enemy == null) {
            return true;
        }
        // 对齐 C++ Wild：Sleep/Attack 目标只接受 Hero。
        if (npcStrategyType == NpcStrategyType.WILD) {
            return !gameUnitQueryService.isHero(enemy);
        }
        // 对齐 C++ Building：
        // - 普通建筑 LookForEnemy(..., ifChooseWildMonster=false) 不把“纯野怪”作为选敌。
        // - 召唤建筑（FatherHeroGUID>0，对应 Java masterGuid>0）允许攻击野怪。
        if (npcStrategyType == NpcStrategyType.BUILDING && enemy instanceof NPC npcEnemy) {
            boolean isWildEnemy =
                gameUnitQueryService.getBehaviorAccess(npcEnemy).resolveAiKind(npcEnemy) == NpcAiKind.WILD;
            boolean summonedBuilding = owner != null && processGameUnitQueryDao.queryMasterGuid(owner) > 0;
            return isWildEnemy && !summonedBuilding;
        }

        return false;
    }

    private boolean shouldReturnAfterCombat() {
        return npcStrategyType == NpcStrategyType.SOLDIER || npcStrategyType == NpcStrategyType.WILD;
    }

    private boolean shouldReturnToAnchorWithoutTarget() {
        if (npcStrategyType == NpcStrategyType.SOLDIER) {
            return !isAtReturnAnchor();
        }
        if (npcStrategyType == NpcStrategyType.WILD) {
            return !isAtPatrolCenter();
        }
        return false;
    }

    private boolean shouldReturnFromCombat() {
        if (currentTarget == null) {
            return false;
        }
        float maxLockRange = config.isCanChase() ? config.getChaseRange() : config.getAttackRange();
        if (npcStrategyType == NpcStrategyType.SOLDIER) {
            return distanceTo(combatAnchorX, combatAnchorZ) > maxLockRange;
        }
        if (npcStrategyType == NpcStrategyType.WILD) {
            return distanceTo(patrolCenterX, patrolCenterZ) > maxLockRange;
        }
        return getDistance(owner, currentTarget) > maxLockRange;
    }

    private boolean isAtReturnAnchor() {
        if (npcStrategyType == NpcStrategyType.SOLDIER && soldierHasReturnTarget) {
            return isNear((float) processGameUnitQueryDao.queryPosX(owner),
                (float) processGameUnitQueryDao.queryPosZ(owner),
                soldierReturnTargetX, soldierReturnTargetZ, 10.0f);
        }
        return isAtPatrolCenter();
    }

    private boolean executeSoldierPatrol(NPC npc) {
        List<Position> path = npc != null ? npcService.getOccupyPath(npc) : Collections.emptyList();
        if (path.isEmpty()) {
            return false;
        }

        while (soldierPathIndex < path.size() - 1) {
            Position currentPoint = path.get(soldierPathIndex);
            // 对齐 C++ CSSAI_Soldier::HeartBeat：用 c_n32PathPointWatchDist=250 判定「已看到当前路径点」
            // （stdafx.h:250 / SSAI_Soldier.cpp:75）。写死成很小的 2 会让被阻挡/略微偏离的小兵永远推不动游标。
            if (!isNear((float) processGameUnitQueryDao.queryPosX(owner),
                (float) processGameUnitQueryDao.queryPosZ(owner),
                processPositionQueryDao.queryX(currentPoint), processPositionQueryDao.queryZ(currentPoint),
                AiBehaviorConsts.SOLDIER_PATH_POINT_WATCH_DIST)) {
                break;
            }
            soldierPathIndex++;
        }

        Position target = path.get(Math.min(soldierPathIndex, path.size() - 1));
        moveToPosition((float) processPositionQueryDao.queryX(target), (float) processPositionQueryDao.queryZ(target));
        return true;
    }

    private void prepareSoldierReturnTarget() {
        if (!(owner instanceof NPC npc)) {
            soldierHasReturnTarget = false;
            return;
        }
        List<Position> path = npcService.getOccupyPath(npc);
        if (path == null || path.isEmpty()) {
            soldierHasReturnTarget = false;
            return;
        }
        PathReturnTarget target = findNearestPathReturnTarget(path, (float) processGameUnitQueryDao.queryPosX(owner),
            (float) processGameUnitQueryDao.queryPosZ(owner));
        if (target == null) {
            soldierHasReturnTarget = false;
            return;
        }
        soldierHasReturnTarget = true;
        soldierReturnTargetX = target.x;
        soldierReturnTargetZ = target.z;
        soldierPathIndex = target.nextIndex;
    }

    private PathReturnTarget findNearestPathReturnTarget(List<Position> path, double x, double z) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        if (path.size() == 1) {
            Position p = path.get(0);
            return new PathReturnTarget((float) processPositionQueryDao.queryX(p),
                (float) processPositionQueryDao.queryZ(p), 0);
        }

        PathReturnTarget best = null;
        double bestDist2 = Double.MAX_VALUE;
        for (int i = 0; i < path.size() - 1; i++) {
            Position a = path.get(i);
            Position b = path.get(i + 1);
            if (a == null || b == null) {
                continue;
            }

            double ax = processPositionQueryDao.queryX(a);
            double az = processPositionQueryDao.queryZ(a);
            double bx = processPositionQueryDao.queryX(b);
            double bz = processPositionQueryDao.queryZ(b);
            double abx = bx - ax;
            double abz = bz - az;
            double ab2 = abx * abx + abz * abz;
            double t = ab2 <= 1e-6 ? 0.0 : (((x - ax) * abx + (z - az) * abz) / ab2);
            t = Math.max(0.0, Math.min(1.0, t));

            double px = ax + abx * t;
            double pz = az + abz * t;
            double dx = x - px;
            double dz = z - pz;
            double dist2 = dx * dx + dz * dz;
            if (dist2 < bestDist2) {
                bestDist2 = dist2;
                best = new PathReturnTarget((float) px, (float) pz, Math.min(i + 1, path.size() - 1));
            }
        }

        return best;
    }

    private void clearCombatIntent(boolean clearEnemyGuid) {
        currentTarget = null;
        threatTable.clear();
        if (clearEnemyGuid) {
            gameUnitWriteAccess.setCurrentEnemyObjGuid(owner, 0);
        }
    }

    private float distanceTo(float x, float z) {
        double dx = (float) processGameUnitQueryDao.queryPosX(owner) - x;
        double dz = (float) processGameUnitQueryDao.queryPosZ(owner) - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private boolean isNear(double x1, double z1, double x2, double z2, float tolerance) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz <= tolerance * tolerance;
    }

    private java.util.Random getBattleRandom() {
        BattleIdentityAccess session =
            owner != null ? processGameUnitQueryDao.queryBattleSession(owner) : null;
        return (session != null) ? session.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
    }

    /**
     * 改变AI状态
     */
    private void changeState(AIState newState, long currentTime) {
        AIState oldState = currentState;

        LOGGER.debug("AI id={} state changed: from={} to={}", processGameUnitQueryDao.queryObjectId(owner), oldState,
            newState);

        // 退出当前状态
        onExitState(oldState);

        // 进入新状态
        currentState = newState;
        stateStartTime = currentTime;
        onEnterState(newState, oldState);
    }

    /**
     * 进入状态时的处理
     */
    private void onEnterState(AIState state, AIState oldState) {
        if (state == AIState.PATROL) {
            isPatrolling = true;
        } else if (state == AIState.COMBAT) {
            if (npcStrategyType == NpcStrategyType.SOLDIER) {
                combatAnchorX = (float) processGameUnitQueryDao.queryPosX(owner);
                combatAnchorZ = (float) processGameUnitQueryDao.queryPosZ(owner);
            }
        } else if (state == AIState.RETURN) {
            if (npcStrategyType == NpcStrategyType.SOLDIER) {
                prepareSoldierReturnTarget();
                clearCombatIntent(true);
            } else if (npcStrategyType == NpcStrategyType.WILD) {
                // Wild 一旦脱战进入归位，就应立即清掉 CurEnemyGUID/仇恨，避免每帧被旧敌对重新唤醒。
                clearCombatIntent(true);
            }
        } else if (state == AIState.IDLE) {
            if (oldState == AIState.RETURN && npcStrategyType == NpcStrategyType.WILD) {
                clearCombatIntent(true);
            }
        } else if (state == AIState.DEAD) {
            // 死亡状态处理
            currentTarget = null;
            enemiesInRange.clear();
            threatTable.clear();
        }
    }

    /**
     * 退出状态时的处理
     */
    private void onExitState(AIState state) {
        if (state == AIState.PATROL) {
            isPatrolling = false;
        }
        // COMBAT 退出战斗状态及其它状态不处理
    }

    /**
     * 执行行为
     */
    private void executeAction(long currentTime) {
        if (currentState == AIState.PATROL) {
            executePatrol(currentTime);
        } else if (currentState == AIState.COMBAT) {
            executeCombat(currentTime);
        } else if (currentState == AIState.RETURN) {
            executeReturn(currentTime);
        } else if (currentState == AIState.CHASE) {
            executeChase(currentTime);
        } else if (currentState == AIState.FLEEING) {
            executeFleeing(currentTime);
        }
        // IDLE / CASTING / STUNNED / DEAD 不执行行为，保持原语义
    }

    /**
     * 执行巡逻行为
     */
    private void executePatrol(long currentTime) {
        if (currentTime - lastMoveTime < config.getMoveInterval()) {
            return;
        }

        if (npcStrategyType == NpcStrategyType.SOLDIER && owner instanceof NPC npc) {
            if (executeSoldierPatrol(npc)) {
                lastMoveTime = currentTime;
            }
            return;
        }

        // 随机选择巡逻范围内的一个点（战斗平面：X/Z）
        java.util.Random rng = getBattleRandom();
        double angle = rng.nextDouble() * 2 * Math.PI;
        double distance = rng.nextDouble() * patrolRadius;

        float targetX = patrolCenterX + (float) (Math.cos(angle) * distance);
        float targetZ = patrolCenterZ + (float) (Math.sin(angle) * distance);

        // 移动到目标点
        moveToPosition(targetX, targetZ);
        lastMoveTime = currentTime;
    }

    /**
     * 执行战斗行为
     */
    private void executeCombat(long currentTime) {
        if (currentTarget == null || processGameUnitQueryDao.queryDead(currentTarget)) {
            return;
        }

        // 对齐 C++：被控/眩晕时不执行主动行为。
        if (gameUnitQueryService.isUnderControl(owner) || processGameUnitQueryDao.queryStunned(owner)) {
            return;
        }

        float distance = getDistance(owner, currentTarget);

        // 如果距离太远，移动接近目标。
        // 对齐 C++：
        // - 禁止追击（站桩/守卫怪）时：不主动靠近
        // - 定身/禁锢时：不能追击移动，但若已在攻击距离内仍可攻击
        if (!isInAttackRange(currentTarget, distance)) {
            if (!config.isCanChase()) {
                return;
            }
            if (processGameUnitQueryDao.queryRooted(owner)) {
                return;
            }
            if (currentTime - lastMoveTime >= config.getMoveInterval()) {
                moveToTarget(currentTarget);
                lastMoveTime = currentTime;
            }
            return;
        }

        // 尝试释放技能
        if (currentTime - lastSkillTime >= config.getSkillInterval()) {
            if (tryUseSkill(currentTime)) {
                lastSkillTime = currentTime;
                return;
            }
        }

        // 普通攻击
        if (currentTime - lastActionTime >= config.getAttackInterval()) {
            attack(currentTarget, currentTime);
            lastActionTime = currentTime;
        }
    }

    /**
     * 执行返回行为
     */
    private void executeReturn(long currentTime) {
        if (currentTime - lastMoveTime < config.getMoveInterval()) {
            return;
        }

        if (npcStrategyType == NpcStrategyType.SOLDIER && soldierHasReturnTarget) {
            moveToPosition(soldierReturnTargetX, soldierReturnTargetZ);
        } else {
            // Wild/默认类型：回出生/巡逻中心点；Building 不会进入该分支。
            moveToPosition(patrolCenterX, patrolCenterZ);
        }

        lastMoveTime = currentTime;
    }

    /**
     * 执行追击行为
     */
    private void executeChase(long currentTime) {
        if (currentTarget == null || processGameUnitQueryDao.queryDead(currentTarget)) {
            return;
        }

        if (currentTime - lastMoveTime >= config.getMoveInterval()) {
            moveToTarget(currentTarget);
            lastMoveTime = currentTime;
        }
    }

    /**
     * 执行逃跑行为
     */
    private void executeFleeing(long currentTime) {
        if (currentTarget == null) {
            return;
        }

        if (currentTime - lastMoveTime >= config.getMoveInterval()) {
            // 计算逃跑方向（远离目标，战斗平面：X/Z）
            float dx =
                (float) processGameUnitQueryDao.queryPosX(owner)
                    - (float) processGameUnitQueryDao.queryPosX(currentTarget);
            float dz =
                (float) processGameUnitQueryDao.queryPosZ(owner)
                    - (float) processGameUnitQueryDao.queryPosZ(currentTarget);
            float distance = (float) Math.sqrt(dx * dx + dz * dz);

            if (distance > 0) {
                float fleeDistance = 100.0f; // 逃跑距离
                float targetX = (float) processGameUnitQueryDao.queryPosX(owner) + (dx / distance) * fleeDistance;
                float targetZ = (float) processGameUnitQueryDao.queryPosZ(owner) + (dz / distance) * fleeDistance;

                moveToPosition(targetX, targetZ);
                lastMoveTime = currentTime;
            }

        }
    }

    /**
     * 尝试使用技能
     */
    private boolean tryUseSkill(long currentTime) {
        if (owner == null || processGameUnitQueryDao.queryDead(owner) || currentTarget == null
            || processGameUnitQueryDao.queryDead(currentTarget)) {
            return false;
        }
        if (!config.isCanUseSkills()) {
            return false;
        }

        // 对齐 C++：沉默时不能释放技能（但可能仍可普攻）。
        if (processGameUnitQueryDao.querySilenced(owner)) {
            return false;
        }

        // 概率门槛（与原实现一致）
        if (getBattleRandom().nextDouble() >= config.getSkillUseProbability()) {
            return false;
        }
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(owner);
        UnitSkillManagerAccess sm =
            (session != null) ? session.getSkillManager(processGameUnitQueryDao.queryObjectId(owner)) : null;
        if (sm == null) {
            return false;
        }

        long now = currentTime > 0 ? currentTime : System.currentTimeMillis();
        ArrayList<Skill> candidates = new ArrayList<>();
        for (Skill skill : sm.getAllSkills()) {
            if (isNpcSkillCandidate(skill)) {
                candidates.add(skill);
            }
        }
        candidates.sort(new NpcSkillComparator(this));

        // 对齐 C++：技能释放走 UnitSkillManagerAccess/startCastSkill，避免旁路写战斗状态；同时不再依赖 HashMap 枚举顺序。
        for (Skill skill : candidates) {
            SkillConfig cfg = skill.getConfig();
            SkillCastRequest request = buildSkillCastRequest(cfg);
            if (cfg == null || request == null) {
                continue;
            }

            boolean ok;
            try {
                ok = sm.startCastSkill(
                    skill.getSkillId(),
                    request.target,
                    request.x,
                    request.y,
                    request.z,
                    now);
            } catch (Exception e) {
                ok = false;
            }

            if (ok) {
                if (LOGGER.isDebugEnabled()) {
                    long targetGuid =
                        request.target != null ? processGameUnitQueryDao.queryObjectId(request.target) : 0L;
                    LOGGER.debug("AI {} cast skill={} target={} priorityBucket={}",
                        processGameUnitQueryDao.queryObjectId(owner), skill.getSkillId(), targetGuid,
                        resolveNpcSkillPriority(cfg));
                }
                return true;
            }
        }

        return false;
    }

    private boolean isNpcSkillCandidate(Skill skill) {
        if (skill == null || skill.getSkillId() <= 0) {
            return false;
        }
        SkillConfig cfg = skill.getConfig();
        return cfg != null
            && cfg.getSkillType() != SkillType.NORMAL_ATTACK
            && buildSkillCastRequest(cfg) != null;
    }

    int resolveNpcSkillPriority(SkillConfig cfg) {
        if (cfg == null) {
            return Integer.MAX_VALUE;
        }
        boolean selfOrNoTarget = isSelfOrNoTargetSkill(cfg);
        SkillType skillType = cfg.getSkillType();
        if (selfOrNoTarget && isStrategicSkillType(skillType)) {
            return 0;
        }
        if (skillType == SkillType.ULTIMATE || skillType == SkillType.CONTROL) {
            return 1;
        }
        if (skillType == SkillType.BUFF
            || skillType == SkillType.DEBUFF
            || skillType == SkillType.UTILITY
            || skillType == SkillType.HEAL) {
            return 2;
        }
        if (skillType == SkillType.AOE) {
            return 3;
        }
        if (selfOrNoTarget) {
            return 4;
        }
        return 5;
    }

    private boolean isStrategicSkillType(SkillType skillType) {
        return skillType == SkillType.ULTIMATE
            || skillType == SkillType.CONTROL
            || skillType == SkillType.BUFF
            || skillType == SkillType.DEBUFF
            || skillType == SkillType.UTILITY
            || skillType == SkillType.HEAL;
    }

    private boolean isSelfOrNoTargetSkill(SkillConfig cfg) {
        if (cfg == null) {
            return false;
        }
        SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();
        return targetCate == SkillTargetCate.SELF
            || !cfg.isRequiresTarget()
            || cfg.getReleaseWay() == ReleaseWay.NO_TARGET
            || (!cfg.isCanTargetEnemy() && cfg.isCanTargetSelf());
    }

    private SkillCastRequest buildSkillCastRequest(SkillConfig cfg) {
        if (cfg == null || owner == null || processGameUnitQueryDao.queryDead(owner)) {
            return null;
        }

        if (currentTarget != null && !processGameUnitQueryDao.queryDead(currentTarget)
            && cfg.isTargetAllowed(owner, currentTarget)) {
            return new SkillCastRequest(currentTarget,
                (float) processGameUnitQueryDao.queryPosX(currentTarget),
                (float) processGameUnitQueryDao.queryPosY(currentTarget),
                (float) processGameUnitQueryDao.queryPosZ(currentTarget));
        }

        SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();
        if (targetCate == SkillTargetCate.SELF || cfg.isCanTargetSelf()) {
            return new SkillCastRequest(owner, (float) processGameUnitQueryDao.queryPosX(owner),
                (float) processGameUnitQueryDao.queryPosY(owner), (float) processGameUnitQueryDao.queryPosZ(owner));
        }

        if (!cfg.isRequiresTarget() || cfg.getReleaseWay() == ReleaseWay.NO_TARGET) {
            return new SkillCastRequest(null, (float) processGameUnitQueryDao.queryPosX(owner),
                (float) processGameUnitQueryDao.queryPosY(owner), (float) processGameUnitQueryDao.queryPosZ(owner));
        }

        return null;
    }

    /**
     * 攻击目标
     */
    private void attack(GameUnit target, long currentTime) {
        if (owner == null || processGameUnitQueryDao.queryDead(owner) || target == null
            || processGameUnitQueryDao.queryDead(target)) {
            return;
        }

        // 对齐 C++：缴械时不能普攻。
        if (processGameUnitQueryDao.queryDisarmed(owner)) {
            return;
        }

        if (!campRelationService.isEnemy(processGameUnitQueryDao.queryCamp(owner),
            processGameUnitQueryDao.queryCamp(target))) {
            return;
        }
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(owner);
        UnitSkillManagerAccess sm =
            (session != null) ? session.getSkillManager(processGameUnitQueryDao.queryObjectId(owner)) : null;
        if (sm == null) {
            return;
        }

        // 对齐 AskAttack：走“普攻技能”入口，避免旁路写伤害。
        // 普攻技能 ID 按单位配置表解析（C++ LoadNPCCfg 取 aun32SkillList 里 bIfNomalAttack 的那条），
        // 不是全局常量 1001。
        int normalAttackSkillId = heroAutoAttackService.resolveNormalAttackSkillId(
            processGameUnitQueryDao.queryBattleSession(owner), owner);
        if (normalAttackSkillId <= 0) {
            return;
        }
        sm.ensureSkill(normalAttackSkillId);
        boolean ok;
        try {
            ok = sm.startCastSkill(
                normalAttackSkillId,
                target,
                (float) processGameUnitQueryDao.queryPosX(target),
                (float) processGameUnitQueryDao.queryPosY(target),
                (float) processGameUnitQueryDao.queryPosZ(target),
                currentTime > 0 ? currentTime : System.currentTimeMillis());
        } catch (Exception e) {
            ok = false;
        }

        if (!ok) {
            return;
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("AI {} normalAttack(skill={}) target={}", processGameUnitQueryDao.queryObjectId(owner),
                normalAttackSkillId,
                processGameUnitQueryDao.queryObjectId(target));
        }

        // 增加威胁值（被攻击的目标威胁值增加）
        float currentThreat = threatTable.getOrDefault(target, 0f);
        threatTable.put(target, currentThreat + config.getAttackThreatIncrease());
    }

    /**
     * 移动到指定位置
     */
    private void moveToPosition(float x, float z) {
        if (owner == null || processGameUnitQueryDao.queryDead(owner)) {
            return;
        }

        // 对齐 C++ CSSAI_Building：建筑 AI 为站桩开火，不应发起移动。
        if (npcStrategyType == NpcStrategyType.BUILDING) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时不允许自主移动。
        if (gameUnitQueryService.isUnderControl(owner) || processGameUnitQueryDao.queryStunned(owner)
            || processGameUnitQueryDao.queryRooted(owner)) {
            return;
        }

        // 对齐 battle MoveTar：由 GameUnit 执行服务端推进。
        double speed = Math.max(0.1, gameUnitQueryService.getMoveSpeed(owner));
        gameUnitQueryService.getMovementAccess(owner).moveToPosition(owner, x, z, speed);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("AI {} MoveTar -> ({}, {}) speed={}", processGameUnitQueryDao.queryObjectId(owner), x, z,
                speed);
        }
    }

    /**
     * 移动接近目标
     */
    private void moveToTarget(GameUnit target) {
        if (target == null) {
            return;
        }

        // 计算接近目标的位置（保持一定距离，战斗平面：X/Z）
        float dx = (float) processGameUnitQueryDao.queryPosX(target) - (float) processGameUnitQueryDao.queryPosX(owner);
        float dz = (float) processGameUnitQueryDao.queryPosZ(target) - (float) processGameUnitQueryDao.queryPosZ(owner);
        float distance = (float) Math.sqrt(dx * dx + dz * dz);

        if (distance > 0) {
            float targetDistance = config.getAttackRange() * 0.8f; // 保持80%攻击距离
            float ratio = targetDistance / distance;

            float targetX = (float) processGameUnitQueryDao.queryPosX(owner) + dx * ratio;
            float targetZ = (float) processGameUnitQueryDao.queryPosZ(owner) + dz * ratio;

            moveToPosition(targetX, targetZ);
        }

    }

    /**
     * 对齐 C++ CSSGameUnit::IfInReleaseSkillRange：普攻距离计入目标碰撞半径，
     * 且 CanWatch 为 XZ 距离严格小于；非建筑策略保持既有 {@code <=} 语义。
     */
    private boolean isInAttackRange(GameUnit target, float distance) {
        if (npcStrategyType != NpcStrategyType.BUILDING) {
            return distance <= config.getAttackRange();
        }

        float range = config.getAttackRange();
        UnitConfig targetCfg = resolveUnitConfig(target);
        if (targetCfg != null && targetCfg.rawCollisionRadius > 0) {
            range += targetCfg.rawCollisionRadius;
        }
        return distance < range;
    }

    private UnitConfig resolveUnitConfig(GameUnit target) {
        if (target == null || owner == null) {
            return null;
        }

        BattleConfigLookup lookup = processGameUnitQueryDao.queryBattleSession(owner);
        if (lookup == null || lookup.getUnitConfig() == null) {
            return null;
        }
        return lookup.getUnitConfig().getConfig(target);
    }

    /**
     * 计算两个单位之间的距离
     */
    private float getDistance(GameUnit unit1, GameUnit unit2) {
        if (unit1 == null || unit2 == null) {
            return Float.MAX_VALUE;
        }

        double dx = (float) processGameUnitQueryDao.queryPosX(unit1) - (float) processGameUnitQueryDao.queryPosX(unit2);
        double dz = (float) processGameUnitQueryDao.queryPosZ(unit1) - (float) processGameUnitQueryDao.queryPosZ(unit2);
        return (float) Math.sqrt(dx * dx + dz * dz);

    }

    /**
     * 检查是否在巡逻中心点
     */
    private boolean isAtPatrolCenter() {
        float distance = (float) Math.sqrt(
            Math.pow((float) processGameUnitQueryDao.queryPosX(owner) - patrolCenterX, 2) +
                Math.pow((float) processGameUnitQueryDao.queryPosZ(owner) - patrolCenterZ, 2));
        return distance <= 10.0f; // 10像素内认为到达
    }

    /**
     * 添加威胁值
     */
    public void addThreat(GameUnit enemy, float threat) {
        if (enemy != null && !processGameUnitQueryDao.queryDead(enemy)) {
            float currentThreat = threatTable.getOrDefault(enemy, 0f);
            threatTable.put(enemy, currentThreat + threat);
        }
    }

    /**
     * 强制设置目标
     */
    public void setTarget(GameUnit target) {
        this.currentTarget = target;
        if (target != null) {
            addThreat(target, config.getForcedTargetThreat());
        }
    }

    /**
     * 设置巡逻中心点
     */
    public void setPatrolCenter(float x, float z, float radius) {
        this.patrolCenterX = x;
        this.patrolCenterZ = z;
        this.patrolRadius = radius;
    }

    // ==================== Getter方法 ====================

    public GameUnit getOwner() {
        return owner;
    }

    public NpcStrategyType getNpcStrategyType() {
        return npcStrategyType;
    }

    public AIConfig getConfig() {
        return config;
    }

    public void setConfig(AIConfig config) {
        this.config = config;
    }

    public AIState getCurrentState() {
        return currentState;
    }

    public GameUnit getCurrentTarget() {
        return currentTarget;
    }

    public Set<GameUnit> getEnemiesInRange() {
        return new HashSet<>(enemiesInRange);
    }

    public Map<GameUnit, Float> getThreatTable() {
        return new HashMap<>(threatTable);
    }
}

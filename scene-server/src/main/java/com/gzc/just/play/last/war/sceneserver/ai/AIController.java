package com.gzc.just.play.last.war.sceneserver.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.combat.HeroAutoAttackUtils;
import com.gzc.just.play.last.war.sceneserver.battle.space.CampRelationUtils;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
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
public class AIController {
    public enum NpcStrategyType {
        DEFAULT, SOLDIER, WILD, BUILDING
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AIController.class);

    private static final float MIN_THREAT_EPSILON = 0.01f;

    /**
     * 对齐 C++ `c_n32PathPointWatchDist = 250`（`SceneServer/SSBattleMgr/stdafx.h:250`）：
     * 小兵走到距当前路径点 250 以内即认为「已看到该点」，游标推进到下一个路径点。
     */
    private static final float SOLDIER_PATH_POINT_WATCH_DIST = 250.0f;

    // 基本属性
    private final GameUnit owner;

    private AIConfigUtils config;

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

    public AIController(GameUnit owner, AIConfigUtils config) {
        this.owner = owner;
        this.config = config != null ? config : AIConfigUtils.createDefault();
        this.npcStrategyType = resolveNpcStrategyType(owner);
        this.currentState = AIState.IDLE;
        this.stateStartTime = System.currentTimeMillis();
        this.lastActionTime = 0;
        this.lastSkillTime = 0;
        this.lastMoveTime = 0;

        // 设置巡逻中心点为当前位置（战斗平面：X/Z）
        this.patrolCenterX = owner != null ? GameUnitUtils.getX(owner) : 0f;
        this.patrolCenterZ = owner != null ? GameUnitUtils.getZ(owner) : 0f;
        this.patrolRadius = this.config.getPatrolRadius();
        this.isPatrolling = false;
        this.soldierPathIndex = 0;
        this.soldierHasReturnTarget = false;
        this.soldierReturnTargetX = this.patrolCenterX;
        this.soldierReturnTargetZ = this.patrolCenterZ;
        this.combatAnchorX = this.patrolCenterX;
        this.combatAnchorZ = this.patrolCenterZ;
    }

    private static NpcStrategyType resolveNpcStrategyType(GameUnit owner) {
        if (!(owner instanceof NPC npc)) {
            return NpcStrategyType.DEFAULT;
        }
        NPC.NpcAiKind kind = GameUnitUtils.getBehaviorAccess(npc).resolveAiKind(npc);
        if (kind == NPC.NpcAiKind.SOLDIER) {
            return NpcStrategyType.SOLDIER;
        }
        if (kind == NPC.NpcAiKind.WILD) {
            return NpcStrategyType.WILD;
        }
        if (kind == NPC.NpcAiKind.BUILDING) {
            return NpcStrategyType.BUILDING;
        }
        return NpcStrategyType.DEFAULT;
    }

    /**
     * AI心跳更新
     */
    public void heartBeat(long currentTime, int tickSpan) {
        if (owner.isDead()) {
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

        if (owner == null || owner.isDead()) {
            return;
        }

        // 对齐 C++：AI 的“敌人列表”来自同一战斗容器内的单位集合（而不是全局单例）。
        BattleUnitSpaceLookup session = GameUnitUtils.getSession(owner);
        if (session == null) {
            return;
        }

        var units = session.getAllUnits();
        if (units == null || units.isEmpty()) {
            return;
        }

        double ox = owner.getPosX();
        double oz = owner.getPosZ();

        float range = Math.max(0f, config.getDetectionRange());
        double r2 = (double) range * (double) range;

        for (GameUnit unit : units) {
            if (unit == null || unit == owner || unit.isDead()) {
                continue;
            }

            if (!CampRelationUtils.isEnemy(owner.getCamp(), unit.getCamp())) {
                continue;
            }

            if (shouldIgnoreEnemyForStrategy(unit)) {
                continue;
            }

            double dx = unit.getPosX() - ox;

            double dz = unit.getPosZ() - oz;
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
        threatTable.entrySet().removeIf(entry -> {
            GameUnit enemy = entry.getKey();
            return enemy == null || enemy.isDead() || shouldIgnoreEnemyForStrategy(enemy);
        });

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
            if (decayedThreat <= MIN_THREAT_EPSILON) {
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
        threat *= (enemy.getCurrentHealth() / (float) enemy.getMaxHealth());
        threat *= (enemy.getPhysicalAttack() / 100.0f);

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
                && !enemy.isDead()
                && !shouldIgnoreEnemyForStrategy(enemy)
                && getDistance(owner, enemy) <= maxLockRange) {
                highestThreat = threat;
                bestTarget = enemy;
            }
        }

        // 如果当前目标已死亡、超出范围或不符合策略过滤，清除目标
        if (currentTarget != null
            && (currentTarget.isDead()
                || getDistance(owner, currentTarget) > maxLockRange
                || shouldIgnoreEnemyForStrategy(currentTarget))) {
            currentTarget = null;
        }

        // 设置新目标
        if (bestTarget != null && bestTarget != currentTarget) {
            currentTarget = bestTarget;
            LOGGER.debug("AI id={} selected new target: targetId={}", owner.getObjectId(), currentTarget.getObjectId());
        }
    }

    private void selectWildTarget() {
        if (currentState == AIState.RETURN) {
            clearCombatIntent(true);
            return;
        }
        BattleUnitSpaceLookup session = GameUnitUtils.getSession(owner);
        long enemyGuid = owner.getCurrentEnemyObjGuid();
        if (session == null || enemyGuid <= 0) {
            currentTarget = null;
            return;
        }

        GameUnit candidate = session.getUnit(enemyGuid);
        if (candidate == null
            || candidate.isDead()
            || !CampRelationUtils.isEnemy(owner.getCamp(), candidate.getCamp())
            || !GameUnitUtils.isHero(candidate)) {
            GameUnitUtils.setCurrentEnemyObjGuid(owner, 0);
            currentTarget = null;
            return;
        }

        currentTarget = candidate;
    }

    /**
     * 状态机处理
     */
    private void processStateMachine(long currentTime) {
        if (owner.isDead()) {
            if (currentState != AIState.DEAD) {
                changeState(AIState.DEAD, currentTime);
            }
            return;
        }

        if (owner.isStunned()) {
            if (currentState != AIState.STUNNED) {
                changeState(AIState.STUNNED, currentTime);
            }
            return;
        }

        if (GameUnitUtils.isCasting(owner)) {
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

        switch (evaluateState) {
            case IDLE:
                if (currentTarget != null) {
                    newState = AIState.COMBAT;
                } else if (config.isCanPatrol() && !isPatrolling) {
                    newState = AIState.PATROL;
                }
                break;

            case PATROL:
                if (currentTarget != null) {
                    newState = AIState.COMBAT;
                } else if (npcStrategyType != NpcStrategyType.SOLDIER && isAtPatrolCenter()) {
                    newState = AIState.IDLE;
                }
                break;

            case COMBAT:
                if (currentTarget == null || currentTarget.isDead()) {
                    newState = shouldReturnAfterCombat() ? AIState.RETURN : AIState.IDLE;
                } else if (shouldReturnFromCombat()) {
                    newState = AIState.RETURN;
                }
                break;

            case RETURN:
                if (currentTarget != null && npcStrategyType != NpcStrategyType.SOLDIER
                    && getDistance(owner, currentTarget) <= config.getAttackRange()) {
                    newState = AIState.COMBAT;
                } else if (isAtReturnAnchor()) {
                    newState = AIState.IDLE;
                }
                break;

            case CHASE:
                if (currentTarget == null || currentTarget.isDead()) {
                    newState = AIState.RETURN;
                } else if (getDistance(owner, currentTarget) <= config.getAttackRange()) {
                    newState = AIState.COMBAT;
                }
                break;

            case FLEEING:
                // 逃跑状态的处理逻辑
                if (currentTarget == null || getDistance(owner, currentTarget) > config.getChaseRange()) {
                    newState = AIState.RETURN;
                }
                break;

            case CASTING:
            case STUNNED:
            case DEAD:
                break;
            default:
                break;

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
            return !GameUnitUtils.isHero(enemy);
        }
        // 对齐 C++ Building：
        // - 普通建筑 LookForEnemy(..., ifChooseWildMonster=false) 不把“纯野怪”作为选敌。
        // - 召唤建筑（FatherHeroGUID>0，对应 Java masterGuid>0）允许攻击野怪。
        if (npcStrategyType == NpcStrategyType.BUILDING && enemy instanceof NPC npcEnemy) {
            boolean isWildEnemy = GameUnitUtils.getBehaviorAccess(npcEnemy).resolveAiKind(npcEnemy)
                == NPC.NpcAiKind.WILD;
            boolean summonedBuilding = owner != null && owner.getMasterGuid() > 0;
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
            return isNear(GameUnitUtils.getX(owner), GameUnitUtils.getZ(owner),
                soldierReturnTargetX, soldierReturnTargetZ, 10.0f);
        }
        return isAtPatrolCenter();
    }

    private boolean executeSoldierPatrol(NPC npc) {
        List<Position> path = npc != null ? npc.getOccupyPath() : Collections.emptyList();
        if (path.isEmpty()) {
            return false;
        }

        while (soldierPathIndex < path.size() - 1) {
            Position currentPoint = path.get(soldierPathIndex);
            // 对齐 C++ CSSAI_Soldier::HeartBeat：用 c_n32PathPointWatchDist=250 判定「已看到当前路径点」
            // （stdafx.h:250 / SSAI_Soldier.cpp:75）。写死成很小的 2 会让被阻挡/略微偏离的小兵永远推不动游标。
            if (!isNear(GameUnitUtils.getX(owner), GameUnitUtils.getZ(owner),
                currentPoint.getX(), currentPoint.getZ(),
                SOLDIER_PATH_POINT_WATCH_DIST)) {
                break;
            }
            soldierPathIndex++;
        }

        Position target = path.get(Math.min(soldierPathIndex, path.size() - 1));
        moveToPosition((float) target.getX(), (float) target.getZ());
        return true;
    }

    private void prepareSoldierReturnTarget() {
        if (!(owner instanceof NPC npc)) {
            soldierHasReturnTarget = false;
            return;
        }
        List<Position> path = npc.getOccupyPath();
        if (path == null || path.isEmpty()) {
            soldierHasReturnTarget = false;
            return;
        }
        PathReturnTarget target = findNearestPathReturnTarget(path, GameUnitUtils.getX(owner),
            GameUnitUtils.getZ(owner));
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
            return new PathReturnTarget((float) p.getX(), (float) p.getZ(), 0);
        }

        PathReturnTarget best = null;
        double bestDist2 = Double.MAX_VALUE;
        for (int i = 0; i < path.size() - 1; i++) {
            Position a = path.get(i);
            Position b = path.get(i + 1);
            if (a == null || b == null) {
                continue;
            }

            double ax = a.getX();
            double az = a.getZ();
            double bx = b.getX();
            double bz = b.getZ();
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
            GameUnitUtils.setCurrentEnemyObjGuid(owner, 0);
        }
    }

    private float distanceTo(float x, float z) {
        double dx = GameUnitUtils.getX(owner) - x;
        double dz = GameUnitUtils.getZ(owner) - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private boolean isNear(double x1, double z1, double x2, double z2, float tolerance) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz <= tolerance * tolerance;
    }

    private java.util.Random getBattleRandom() {
        BattleIdentityAccess session =
            owner != null ? GameUnitUtils.getSession(owner) : null;
        return (session != null) ? session.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
    }

    /**
     * 改变AI状态
     */
    private void changeState(AIState newState, long currentTime) {
        AIState oldState = currentState;

        LOGGER.debug("AI id={} state changed: from={} to={}", owner.getObjectId(), oldState, newState);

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
        switch (state) {
            case PATROL:
                isPatrolling = true;
                break;
            case COMBAT:
                if (npcStrategyType == NpcStrategyType.SOLDIER) {
                    combatAnchorX = GameUnitUtils.getX(owner);
                    combatAnchorZ = GameUnitUtils.getZ(owner);
                }
                break;
            case RETURN:
                if (npcStrategyType == NpcStrategyType.SOLDIER) {
                    prepareSoldierReturnTarget();
                    clearCombatIntent(true);
                } else if (npcStrategyType == NpcStrategyType.WILD) {
                    // Wild 一旦脱战进入归位，就应立即清掉 CurEnemyGUID/仇恨，避免每帧被旧敌对重新唤醒。
                    clearCombatIntent(true);
                }
                break;

            case IDLE:
                if (oldState == AIState.RETURN && npcStrategyType == NpcStrategyType.WILD) {
                    clearCombatIntent(true);
                }
                break;
            case DEAD:
                // 死亡状态处理
                currentTarget = null;
                enemiesInRange.clear();
                threatTable.clear();
                break;
            default:
                break;
        }
    }

    /**
     * 退出状态时的处理
     */
    private void onExitState(AIState state) {
        switch (state) {
            case PATROL:
                isPatrolling = false;
                break;
            case COMBAT:
                // 退出战斗状态时的处理
                break;
            default:
                break;
        }
    }

    /**
     * 执行行为
     */
    private void executeAction(long currentTime) {
        switch (currentState) {
            case IDLE:
                // 空闲状态，可能执行一些随机行为
                break;

            case PATROL:
                executePatrol(currentTime);
                break;

            case COMBAT:
                executeCombat(currentTime);
                break;

            case RETURN:
                executeReturn(currentTime);
                break;

            case CASTING:
                // 技能释放中，不执行其他行为
                break;

            case STUNNED:
                // 被控状态由外部控制，这里不执行行为
                break;

            case CHASE:
                executeChase(currentTime);
                break;

            case FLEEING:
                executeFleeing(currentTime);
                break;

            case DEAD:
                // 死亡状态不执行任何行为
                break;
            default:
                break;

        }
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
        if (currentTarget == null || currentTarget.isDead()) {
            return;
        }

        // 对齐 C++：被控/眩晕时不执行主动行为。
        if (GameUnitUtils.isUnderControl(owner) || owner.isStunned()) {
            return;
        }

        float distance = getDistance(owner, currentTarget);

        // 如果距离太远，移动接近目标。
        // 对齐 C++：
        // - 禁止追击（站桩/守卫怪）时：不主动靠近
        // - 定身/禁锢时：不能追击移动，但若已在攻击距离内仍可攻击
        if (distance > config.getAttackRange()) {
            if (!config.isCanChase()) {
                return;
            }
            if (owner.isRooted()) {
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
        if (currentTarget == null || currentTarget.isDead()) {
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
            float dx = GameUnitUtils.getX(owner) - GameUnitUtils.getX(currentTarget);
            float dz = GameUnitUtils.getZ(owner) - GameUnitUtils.getZ(currentTarget);
            float distance = (float) Math.sqrt(dx * dx + dz * dz);

            if (distance > 0) {
                float fleeDistance = 100.0f; // 逃跑距离
                float targetX = GameUnitUtils.getX(owner) + (dx / distance) * fleeDistance;
                float targetZ = GameUnitUtils.getZ(owner) + (dz / distance) * fleeDistance;

                moveToPosition(targetX, targetZ);
                lastMoveTime = currentTime;
            }

        }
    }

    /**
     * 尝试使用技能
     */
    private boolean tryUseSkill(long currentTime) {
        if (owner == null || owner.isDead() || currentTarget == null || currentTarget.isDead()) {
            return false;
        }
        if (!config.isCanUseSkills()) {
            return false;
        }

        // 对齐 C++：沉默时不能释放技能（但可能仍可普攻）。
        if (owner.isSilenced()) {
            return false;
        }

        // 概率门槛（与原实现一致）
        if (getBattleRandom().nextDouble() >= config.getSkillUseProbability()) {
            return false;
        }
        BattleUnitSpaceLookup session = GameUnitUtils.getSession(owner);
        SkillManager sm = (session != null) ? session.getSkillManager(owner.getObjectId()) : null;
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
        candidates.sort(Comparator
            .comparingInt((Skill skill) -> resolveNpcSkillPriority(skill.getConfig()))
            .thenComparingInt(
                skill -> skill.getConfig() != null ? skill.getConfig().getCooldownTime() : Integer.MAX_VALUE)
            .thenComparing(Comparator.comparingDouble((Skill skill) -> {
                SkillConfig cfg = skill.getConfig();
                return cfg != null ? cfg.getCastRange() : 0d;
            }).reversed())
            .thenComparingInt(Skill::getSkillId));

        // 对齐 C++：技能释放走 SkillManager/startCastSkill，避免旁路写战斗状态；同时不再依赖 HashMap 枚举顺序。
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
                    long targetGuid = request.target != null ? request.target.getObjectId() : 0L;
                    LOGGER.debug("AI {} cast skill={} target={} priorityBucket={}",
                        owner.getObjectId(), skill.getSkillId(), targetGuid, resolveNpcSkillPriority(cfg));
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

    private int resolveNpcSkillPriority(SkillConfig cfg) {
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
        SkillConfig.SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();
        return targetCate == SkillConfig.SkillTargetCate.SELF
            || !cfg.isRequiresTarget()
            || cfg.getReleaseWay() == SkillConfig.ReleaseWay.NO_TARGET
            || (!cfg.isCanTargetEnemy() && cfg.isCanTargetSelf());
    }

    private SkillCastRequest buildSkillCastRequest(SkillConfig cfg) {
        if (cfg == null || owner == null || owner.isDead()) {
            return null;
        }

        if (currentTarget != null && !currentTarget.isDead() && cfg.isTargetAllowed(owner, currentTarget)) {
            return new SkillCastRequest(currentTarget,
                GameUnitUtils.getX(currentTarget), GameUnitUtils.getY(currentTarget),
                GameUnitUtils.getZ(currentTarget));
        }

        SkillConfig.SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();
        if (targetCate == SkillConfig.SkillTargetCate.SELF || cfg.isCanTargetSelf()) {
            return new SkillCastRequest(owner, GameUnitUtils.getX(owner),
                GameUnitUtils.getY(owner), GameUnitUtils.getZ(owner));
        }

        if (!cfg.isRequiresTarget() || cfg.getReleaseWay() == SkillConfig.ReleaseWay.NO_TARGET) {
            return new SkillCastRequest(null, GameUnitUtils.getX(owner),
                GameUnitUtils.getY(owner), GameUnitUtils.getZ(owner));
        }

        return null;
    }

    /**
     * 攻击目标
     */
    private void attack(GameUnit target, long currentTime) {
        if (owner == null || owner.isDead() || target == null || target.isDead()) {
            return;
        }

        // 对齐 C++：缴械时不能普攻。
        if (owner.isDisarmed()) {
            return;
        }

        if (!CampRelationUtils.isEnemy(owner.getCamp(), target.getCamp())) {
            return;
        }
        BattleUnitSpaceLookup session = GameUnitUtils.getSession(owner);
        SkillManager sm = (session != null) ? session.getSkillManager(owner.getObjectId()) : null;
        if (sm == null) {
            return;
        }

        // 对齐 AskAttack：走“普攻技能”入口，避免旁路写伤害。
        // 普攻技能 ID 按单位配置表解析（C++ LoadNPCCfg 取 aun32SkillList 里 bIfNomalAttack 的那条），
        // 不是全局常量 1001。
        int normalAttackSkillId = HeroAutoAttackUtils.resolveNormalAttackSkillId(
            GameUnitUtils.getSession(owner), owner);
        if (normalAttackSkillId <= 0) {
            return;
        }
        sm.ensureSkill(normalAttackSkillId);
        boolean ok;
        try {
            ok = sm.startCastSkill(
                normalAttackSkillId,
                target,
                GameUnitUtils.getX(target),
                GameUnitUtils.getY(target),
                GameUnitUtils.getZ(target),
                currentTime > 0 ? currentTime : System.currentTimeMillis());
        } catch (Exception e) {
            ok = false;
        }

        if (!ok) {
            return;
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("AI {} normalAttack(skill={}) target={}", owner.getObjectId(), normalAttackSkillId,
                target.getObjectId());
        }

        // 增加威胁值（被攻击的目标威胁值增加）
        float currentThreat = threatTable.getOrDefault(target, 0f);
        threatTable.put(target, currentThreat + config.getAttackThreatIncrease());
    }

    /**
     * 移动到指定位置
     */
    private void moveToPosition(float x, float z) {
        if (owner == null || owner.isDead()) {
            return;
        }

        // 对齐 C++ CSSAI_Building：建筑 AI 为站桩开火，不应发起移动。
        if (npcStrategyType == NpcStrategyType.BUILDING) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时不允许自主移动。
        if (GameUnitUtils.isUnderControl(owner) || owner.isStunned() || owner.isRooted()) {
            return;
        }

        // 对齐 battle MoveTar：由 GameUnit 执行服务端推进。
        double speed = Math.max(0.1, GameUnitUtils.getMoveSpeed(owner));
        GameUnitUtils.getMovementAccess(owner).moveToPosition(owner, x, z, speed);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("AI {} MoveTar -> ({}, {}) speed={}", owner.getObjectId(), x, z, speed);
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
        float dx = GameUnitUtils.getX(target) - GameUnitUtils.getX(owner);
        float dz = GameUnitUtils.getZ(target) - GameUnitUtils.getZ(owner);
        float distance = (float) Math.sqrt(dx * dx + dz * dz);

        if (distance > 0) {
            float targetDistance = config.getAttackRange() * 0.8f; // 保持80%攻击距离
            float ratio = targetDistance / distance;

            float targetX = GameUnitUtils.getX(owner) + dx * ratio;
            float targetZ = GameUnitUtils.getZ(owner) + dz * ratio;

            moveToPosition(targetX, targetZ);
        }

    }

    /**
     * 计算两个单位之间的距离
     */
    private float getDistance(GameUnit unit1, GameUnit unit2) {
        if (unit1 == null || unit2 == null) {
            return Float.MAX_VALUE;
        }

        double dx = unit1.getX() - unit2.getX();
        double dz = unit1.getZ() - unit2.getZ();
        return (float) Math.sqrt(dx * dx + dz * dz);

    }

    /**
     * 检查是否在巡逻中心点
     */
    private boolean isAtPatrolCenter() {
        float distance = (float) Math.sqrt(
            Math.pow(GameUnitUtils.getX(owner) - patrolCenterX, 2) +
                Math.pow(GameUnitUtils.getZ(owner) - patrolCenterZ, 2));
        return distance <= 10.0f; // 10像素内认为到达
    }

    /**
     * 添加威胁值
     */
    public void addThreat(GameUnit enemy, float threat) {
        if (enemy != null && !enemy.isDead()) {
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

    private static final class PathReturnTarget {
        private final float x;

        private final float z;

        private final int nextIndex;

        private PathReturnTarget(float x, float z, int nextIndex) {
            this.x = x;
            this.z = z;
            this.nextIndex = nextIndex;
        }
    }

    private static final class SkillCastRequest {
        private final GameUnit target;

        private final float x;

        private final float y;

        private final float z;

        private SkillCastRequest(GameUnit target, float x, float y, float z) {
            this.target = target;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    // ==================== Getter方法 ====================

    public GameUnit getOwner() {
        return owner;
    }

    public NpcStrategyType getNpcStrategyType() {
        return npcStrategyType;
    }

    public AIConfigUtils getConfig() {
        return config;
    }

    public void setConfig(AIConfigUtils config) {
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

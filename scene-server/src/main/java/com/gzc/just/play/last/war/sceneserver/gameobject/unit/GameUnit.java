package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AIController;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * 游戏单位基类 - 具有战斗属性的游戏对象
 *
 * 对应C++ SSGameUnit
 * 继承自GameObject，表示可以在战斗中参与的单位（英雄、NPC、士兵等）
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
public abstract class GameUnit extends GameObject {

    /** 所属战斗：对齐 C++ CSSGameObject::m_pcBattle，构造时注入，生命周期内不变。 */
    private final BattleUnitContext battleSession;

    /** 锁定目标 objguid：对齐 C++ CSSGameUnit::GetLockedTargetGUID / ClearLockedTargetGUID，0 表示未锁定。 */
    private long lockedTargetObjGuid;

    /**
     * 返回本单位的所属战斗（对齐 C++ GetCurBattle()）。
     *
     * <p>构造时未注入战斗上下文时返回 null（当前仅测试直接 new 单位时出现）。
     */
    public BattleUnitContext getSession() {
        return battleSession;
    }

    /**
     * 取得本场战斗的 combat 能力入口（纯访问器，不含业务逻辑）。
     * 未注入战斗上下文的 standalone 单位返回无状态的本地实现。
     */
    public BattleCombatAccess getCombatAccess() {
        BattleUnitContext session = getSession();
        return session != null ? session : new BattleUnitCombatService();
    }

    /**
     * 取得本场战斗的 movement 能力入口（纯访问器，不含业务逻辑）。
     * 未注入战斗上下文的 standalone 单位返回无状态的本地实现。
     */
    public BattleMovementAccess getMovementAccess() {
        BattleUnitContext session = getSession();
        return session != null ? session : new BattleUnitMovementService();
    }

    /**
     * 返回本单位的锁定目标 objguid（对齐 C++ GetLockedTargetGUID）。
     *
     * @return 锁定目标的 objguid；未锁定时返回 0
     */
    public long getLockedTargetObjGuid() {
        return lockedTargetObjGuid;
    }

    /**
     * 设置本单位的锁定目标 objguid（对齐 C++ AskLockTar 的赋值分支与 ClearLockedTargetGUID）。
     *
     * @param targetObjGuid 目标 objguid；小于等于 0 表示清除锁定
     */
    public void setLockedTargetObjGuid(long targetObjGuid) {
        this.lockedTargetObjGuid = targetObjGuid > 0 ? targetObjGuid : 0L;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GameUnit.class);

    private static final long serialVersionUID = 1L;

    // 战斗属性
    private int maxHealth;              // 最大生命值

    private int currentHealth;          // 当前生命值

    private int maxMana;                // 最大魔力

    private int currentMana;            // 当前魔力

    private int personalCp;             // 个人CP（对齐 C++ PersonCP）

    private int teamCp;                 // 团队CP（对齐 C++ TeamCP）

    // 攻防属性

    private double attack;              // 攻击力

    private double defense;             // 防御力

    /** 移动运行态（纯数据载体，由 BattleUnitMovementService 读写）。 */
    private final UnitMovementState movement = new UnitMovementState();

    /** 取得移动运行态（纯访问器，不含业务逻辑）。 */
    public UnitMovementState getMovement() {
        return movement;
    }

    private double criticalRate;        // 暴击率（0-1）

    // 状态
    private boolean alive;              // 是否活着

    private boolean dead;               // 是否已死亡

    private long deathTime;             // 死亡时间

    /** 回生/复活中的中间态（对齐 C++ BeginAction_Reliving/EndAction_Reliving 的最小语义）。 */
    private boolean reliving;

    /** 回生预计结束时间（ms）。 */
    private long reliveEndTimeMillis;

    /**
     * 攻击距离（对齐 C++ GetFPData(eEffectCAte_AttackDist) / SFightProperty.n32AttackDist）。
     * 普攻与索敌的距离判定以它为准；0 表示未配置，判定时回退到技能配置的释放距离。
     */
    private int attackDist;

    /**
     * 召唤物总寿命（ms）。
     * <p>
     * 对齐 C++ `SetObjTotalLife`：当寿命到期时应自动消失（BattleUnitContext 统一回收）。
     * 0 表示不限制寿命。
     */
    private int summonTotalLifeTimeMs = 0;

    /** 召唤物到期时间戳（ms；0 表示未设置/不限制）。 */
    private long summonExpireAtMillis = 0;

    /** 移动模式：无 / 方向 / 目标点 / 强制位移。 */
    public enum MoveMode {
        NONE, DIR, TARGET, FORCE
    }

    /**
     * 对齐 C++ MoveEffect 的 MoveHolder：用于在强制位移结束/被打断时回调持有者清理状态。
     * <p>
     * 当前 Java 侧仅做边界语义落点；具体技能效果对象可在后续移植中实现该接口。
     */
    public interface MoveHolder {
        void onForceMoveStopped(GameUnit unit, int effectId, boolean finished);
    }

    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    private static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    /** 当前 Java 侧尚无单位碰撞半径配置，先用常量近似（与 MoveTar 侧保持一致）。 */
    public static final double DEFAULT_UNIT_RADIUS = 0.40;

    /**
     * 可选覆盖：由 {@link com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager} 等在创建时写入。
     * <p>
     * 默认值为 NaN 表示“未覆盖，走原有默认逻辑”。
     */
    private double collisionRadiusOverride = Double.NaN;

    /** 可选覆盖：碰撞类型（null 表示未覆盖）。 */
    private ImpactType impactTypeOverride;

    /** 可选覆盖：碰撞组（null 表示未覆盖）。 */
    private ImpactGroup impactGroupOverride;

    /** 可选覆盖：表现层投射物发射偏移（对齐 C++ `GetEmitPos`）。 */
    private Vector3 emitPosOffsetOverride = Vector3.ZERO;

    /** 可选覆盖：表现层投射物命中偏移（对齐 C++ `GetOnHitPos`）。 */
    private Vector3 onHitPosOffsetOverride = Vector3.ZERO;

    /**
     * 对齐 C++ `SSMoveObjectImpactType`：动态碰撞的碰撞类型。
     */
    public enum ImpactType {
        NO_IMPACT, GROUP, ALL
    }

    /**
     * 对齐 C++ `SSImpactGruop`：动态碰撞分组。
     */
    public enum ImpactGroup {
        NONE, HERO, SOLDIER, ZHUZI, WILD, ALL
    }

    /**
     * 允许配置覆盖碰撞半径（对齐 C++ `GetColRadius`）。
     */
    public void setCollisionRadius(double collisionRadius) {
        this.collisionRadiusOverride = collisionRadius;
    }

    /**
     * 允许配置覆盖碰撞类型（对齐 C++ `SSMoveObjectImpactType`）。
     */
    public void setImpactType(ImpactType impactType) {
        this.impactTypeOverride = impactType;
    }

    /**
     * 允许配置覆盖碰撞组（对齐 C++ `SSImpactGruop`）。
     */
    public void setImpactGroupId(ImpactGroup impactGroup) {
        this.impactGroupOverride = impactGroup;
    }

    /**
     * 配置覆盖投射物发射偏移（对齐 C++ `GetEmitPos`）。
     */
    public void setEmitPosOffset(Vector3 emitPosOffset) {
        this.emitPosOffsetOverride = sanitizeOffset(emitPosOffset);
    }

    /**
     * 配置覆盖投射物命中偏移（对齐 C++ `GetOnHitPos`）。
     */
    public void setOnHitPosOffset(Vector3 onHitPosOffset) {
        this.onHitPosOffsetOverride = sanitizeOffset(onHitPosOffset);
    }

    /**
     * 对齐 C++：默认发射位置 = 当前坐标 + `cEmitPos`。
     */
    public Position getEmitPosition() {
        return applyPositionOffset(getPosition(), emitPosOffsetOverride);
    }

    /**
     * 对齐 C++：默认命中位置 = 当前坐标 + `cOnHitPos`。
     */
    public Position getOnHitPosition() {
        return applyPositionOffset(getPosition(), onHitPosOffsetOverride);
    }

    private static Vector3 sanitizeOffset(Vector3 offset) {
        if (offset == null) {
            return Vector3.ZERO;
        }
        return new Vector3(offset.getX(), offset.getY(), offset.getZ());
    }

    private static Position applyPositionOffset(Position basePos, Vector3 offset) {
        if (basePos == null) {
            return null;
        }
        Vector3 safeOffset = sanitizeOffset(offset);
        return new Position(
            basePos.getX() + safeOffset.getX(),
            basePos.getY() + safeOffset.getY(),
            basePos.getZ() + safeOffset.getZ());
    }

    /**
     * 默认碰撞类型：

     * - BUILDING：全碰撞（对齐 C++ 建筑 `SSMoveObjectImpactType_ALL`）
     * - 其他：组碰撞
     */
    public ImpactType getImpactType() {
        ImpactType override = impactTypeOverride;
        if (override != null) {
            return override;
        }
        GameObjectType t = getObjectType();
        if (t == GameObjectType.BUILDING) {
            return ImpactType.ALL;
        }
        return ImpactType.GROUP;
    }

    /**
     * 默认碰撞组：按对象类型映射（对齐 C++ `GetDefalutImpactGruopID` 的主干）。
     */
    public ImpactGroup getImpactGroupId() {
        ImpactGroup g = impactGroupOverride;

        if (g == null) {
            GameObjectType t = getObjectType();
            if (t == GameObjectType.HERO) {
                g = ImpactGroup.HERO;
            } else if (t == GameObjectType.SOLDIER) {
                g = ImpactGroup.SOLDIER;
            } else if (t == GameObjectType.MONSTER) {
                g = ImpactGroup.WILD;
            } else if (t == GameObjectType.BUILDING) {
                g = ImpactGroup.ALL;
            } else if (t == GameObjectType.NPC) {
                // 当前 Java 侧尚未细分 NPC 子类，先按士兵组近似。
                g = ImpactGroup.SOLDIER;
            } else {
                g = ImpactGroup.NONE;
            }
        }

        // 对齐 C++ SSNPC::GetDefalutImpactGruopID：
        // - 野怪（WideAnimal）若 belongAltar>0，则“祭坛兵”碰撞组按 SOLDIER 处理。
        // 说明：impactGroupOverride 通常来自 NPCCfg（npcCate=WideAnimal => WILD），这里在其基础上做运行时覆盖。
        if (this instanceof NPC npc && npc.getBelongAltar() > 0) {
            if (g == ImpactGroup.WILD) {
                return ImpactGroup.SOLDIER;
            }
        }

        return g;
    }

    /**
     * 对齐 C++ `GetColRadius`：动态碰撞半径（世界坐标）。
     */
    public double getCollisionRadius() {
        double v = collisionRadiusOverride;
        return Double.isNaN(v) ? DEFAULT_UNIT_RADIUS : v;
    }

    /**
     * 对齐 C++ `IfCanImpact`：是否参与动态碰撞。
     */
    public boolean ifCanImpact() {
        return isActive()
            && !isDestroyed()
            && !isDead()
            && getCollisionRadius() > 0
            && getImpactType() != ImpactType.NO_IMPACT;
    }

    /**
     * 对齐 C++ `IfPosImpact`：碰撞规则（Group/All/NoImpact）。
     * <p>
     * 说明：
     * - mover=GROUP：仅与“同组 + ALL组(建筑等)”碰撞
     * - mover=ALL：与所有可碰撞体碰撞
     * - mover=NO_IMPACT：不与任何对象碰撞
     */
    public boolean canCollideWith(GameUnit obstacle) {
        if (obstacle == null) {
            return false;
        }

        ImpactType moverType = getImpactType();
        if (moverType == ImpactType.NO_IMPACT) {
            return false;
        }
        if (obstacle.getImpactType() == ImpactType.NO_IMPACT) {
            return false;
        }

        if (moverType == ImpactType.GROUP) {
            ImpactGroup mg = getImpactGroupId();
            ImpactGroup og = obstacle.getImpactGroupId();
            return og == mg || og == ImpactGroup.ALL;
        }

        // mover=ALL
        return true;
    }

    // 战斗相关

    private GameUnit currentTarget;     // 当前目标

    /**
     * 通用 NPC AI（对齐 C++ `SSAI`/`AIController` 的最小闭环）。
     * <p>
     * 说明：
     * - 仅当外部显式注入时启用（默认 null）。
     * - 由 {@link #onHeartBeat(long, long)} 在 battle tick 内驱动（对齐 C++ CSSGameUnit::OnHeartBeat()）。
     */
    private transient AIController aiController;

    public AIController getAiController() {
        return aiController;
    }

    public void setAiController(AIController aiController) {
        this.aiController = aiController;
    }

    /**
     * 对齐 C++ `CurAtkGUID`：当前正在攻击的目标 objGuid。
     * <p>
     * 说明：仅在实际扣血 > 0 时更新（护盾完全吸收不更新）。
     */
    private long currentAttackerObjGuid = 0;

    /**
     * 对齐 C++ `CurEnemyGUID`：当前敌对目标（最近一次对自己造成有效扣血的攻击者）objGuid。
     */
    private long currentEnemyObjGuid = 0;

    /**
     * HP 最近一次变化原因（用于广播 reason）。
     * <p>
     * 默认按 NormalHurt；在实际扣血/恢复/技能消耗等入口处会覆盖。
     */
    private transient GSToGC.HPMPChangeReason lastHpChangeReason =
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt;

    /** MP 最近一次变化原因（用于广播 reason）。 */
    private transient GSToGC.HPMPChangeReason lastMpChangeReason =
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;

    // ==================== 技能态 SyncState（Prepare/Releasing/Using/Lasting） ====================

    /** 当前技能态（用于对齐 C++ `SyncState` 的四类技能动作状态消息）。 */
    private transient com.gzc.just.play.last.war.sceneserver.skill.SkillState skillSyncState =
        com.gzc.just.play.last.war.sceneserver.skill.SkillState.FREE;

    /** 当前技能态对应 skillId。 */
    private transient int skillSyncSkillId = 0;

    /** 当前技能态对应 targuid（无目标时为 0）。 */
    private transient long skillSyncTargetGuid = 0;

    private int totalDamageDealt;       // 总伤害输出

    private int totalDamageReceived;    // 总伤害承受

    private int killCount;              // 击杀数

    private int deathCount;             // 死亡次数

    // 监听器
    private transient List<GameUnitListener> listeners;

    // 恢复管理
    private long lastHealthRecoverTime; // 最后恢复生命值的时间

    private long lastManaRecoverTime;   // 最后恢复魔力的时间

    private double healthRecoverRate;   // 生命恢复速率（每秒）

    private double manaRecoverRate;     // 魔力恢复速率（每秒）

    private long healthRecoverDelay = 5000; // 生命恢复延迟（ms）：受伤后多久开始恢复

    private long manaRecoverDelay = 3000;   // 魔力恢复延迟（ms）：消耗后多久开始恢复

    private long lastDamageTakenTimeMillis = 0;

    private long lastManaConsumeTimeMillis = 0;

    // ==================== 受击记录（机器人 AI：BeHurted 80013） ====================
    // 说明：C++ `CSSHero::GetHurtMeList(windowMs, &map)` 用于 AI 条件判断；Java 侧用一个小 ring buffer 记录最近受击事件。
    // 注意：该记录只用于 AI 条件（不参与战斗数值计算）。
    private final transient Object hurtRecordLock = new Object();

    private final transient long[] hurtTimesMillis = new long[16];

    private final transient int[] hurtAmounts = new int[16];

    /** 伤害来源类型：1 任意/未知, 2 兵, 3 英雄, 4 建筑（对齐 RobotAICfg 80013 参数语义） */
    private final transient int[] hurtSourceTypes = new int[16];

    /** 伤害来源 objGuid（用于 80020/80021 追溯“最近攻击友军的英雄”）。 */
    private final transient long[] hurtAttackerObjGuids = new long[16];

    private transient int hurtRecordPos = 0;

    private transient double healthRecoverAccumulator = 0;

    private transient double manaRecoverAccumulator = 0;

    // 护盾（吸收伤害）：与 BUFF/DEBUFF 不同，护盾需要接入最终扣血链路。
    private int shieldValue = 0;

    /** 0 表示无护盾；>0 表示护盾到期时间戳（ms）。 */
    private long shieldExpireTimeMillis = 0;

    // Getter和Setter方法

    public int getMaxHealth() {
        return maxHealth;
    }

    public void setMaxHealth(int maxHealth) {
        this.maxHealth = maxHealth;
    }

    public int getCurrentHealth() {
        return currentHealth;
    }

    public void setCurrentHealth(int currentHealth) {
        this.currentHealth = currentHealth;
    }

    public int getMaxMana() {
        return maxMana;
    }

    public void setMaxMana(int maxMana) {
        this.maxMana = maxMana;
    }

    public int getCurrentMana() {
        return currentMana;
    }

    public void setCurrentMana(int currentMana) {
        this.currentMana = currentMana;
    }

    public int getPersonalCp() {
        return personalCp;
    }

    public void setPersonalCp(int personalCp) {
        this.personalCp = Math.max(0, personalCp);
    }

    public int getTeamCp() {
        return teamCp;
    }

    public void setTeamCp(int teamCp) {
        this.teamCp = Math.max(0, teamCp);
    }

    public boolean changePersonalCp(int delta) {
        int next = personalCp + delta;
        if (next < 0) {
            return false;
        }
        personalCp = next;
        return true;
    }

    public boolean changeTeamCp(int delta) {
        int next = teamCp + delta;
        if (next < 0) {
            return false;
        }
        teamCp = next;
        return true;
    }

    public double getAttack() {

        return attack;
    }

    public void setAttack(double attack) {
        this.attack = attack;
    }

    public double getDefense() {
        return defense;
    }

    public void setDefense(double defense) {
        this.defense = defense;
    }

    public double getSpeed() {
        return movement.speed;
    }

    public void setSpeed(double speed) {
        movement.speed = speed;
    }

    public double getCriticalRate() {
        return criticalRate;
    }

    public void setCriticalRate(double criticalRate) {
        // 兼容旧字段（0-1）与新字段（万分比）。
        double v = Math.max(0.0, Math.min(1.0, criticalRate));
        this.criticalRate = v;
        this.critRate = (int) Math.round(v * 10000.0);
    }

    public boolean isAlive() {
        return alive;
    }

    public void setAlive(boolean alive) {
        this.alive = alive;
    }

    public boolean isDead() {
        return dead;
    }

    public void setDead(boolean dead) {
        this.dead = dead;
    }

    public boolean isUnderControl() {
        return movement.underControl;
    }

    public void setUnderControl(boolean underControl) {
        // 对齐 C++：如果“被控状态”被外部清掉，且当前正由 MoveEffect 持有 FORCE 位移，则视为位移被打断。
        if (!underControl && movement.underControl
            && movement.moveMode == MoveMode.FORCE && movement.forceMoveAppliedControl) {
            getMovementAccess().stopMove(this, false);
        }
        movement.underControl = underControl;
    }

    /**
     * 是否正在施法/读条（AI 使用，当前简化实现）
     */
    public boolean isCasting() {
        return false;
    }

    public long getDeathTime() {
        return deathTime;
    }

    public void setDeathTime(long deathTime) {
        this.deathTime = deathTime;
    }

    public int getSummonTotalLifeTimeMs() {
        return summonTotalLifeTimeMs;
    }

    public long getSummonExpireAtMillis() {
        return summonExpireAtMillis;
    }

    /**
     * 设置召唤物寿命（对齐 C++ SetObjTotalLife）。
     */
    public void setSummonTotalLife(int totalLifeTimeMs, long nowMillis) {
        int life = Math.max(0, totalLifeTimeMs);
        this.summonTotalLifeTimeMs = life;

        if (life <= 0) {
            this.summonExpireAtMillis = 0;
            return;
        }

        long now = (nowMillis > 0) ? nowMillis : System.currentTimeMillis();
        this.summonExpireAtMillis = now + (long) life;
    }

    public int getSummonRestLifeTimeMs(long nowMillis) {
        if (summonExpireAtMillis <= 0) {
            return 0;
        }
        long now = (nowMillis > 0) ? nowMillis : System.currentTimeMillis();
        long rest = summonExpireAtMillis - now;
        if (rest <= 0) {
            return 0;
        }
        return rest > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rest;
    }

    public boolean isMoving() {
        return movement.moving;
    }

    public void setMoving(boolean moving) {
        movement.moving = moving;
    }

    public double getMoveSpeed() {
        return movement.moveSpeed;
    }

    public void setMoveSpeed(double moveSpeed) {
        movement.moveSpeed = moveSpeed;
    }

    public GameUnit getCurrentTarget() {
        return currentTarget;
    }

    public void setCurrentTarget(GameUnit currentTarget) {
        this.currentTarget = currentTarget;
    }

    public int getTotalDamageDealt() {
        return totalDamageDealt;
    }

    public void setTotalDamageDealt(int totalDamageDealt) {
        this.totalDamageDealt = totalDamageDealt;
    }

    public int getTotalDamageReceived() {
        return totalDamageReceived;
    }

    public void setTotalDamageReceived(int totalDamageReceived) {
        this.totalDamageReceived = totalDamageReceived;
    }

    public int getKillCount() {
        return killCount;
    }

    public void setKillCount(int killCount) {
        this.killCount = killCount;
    }

    public int getDeathCount() {
        return deathCount;
    }

    public void setDeathCount(int deathCount) {
        this.deathCount = deathCount;
    }

    public List<GameUnitListener> getListeners() {
        return listeners;
    }

    public void setListeners(List<GameUnitListener> listeners) {
        this.listeners = listeners;
    }

    public long getLastHealthRecoverTime() {
        return lastHealthRecoverTime;
    }

    public void setLastHealthRecoverTime(long lastHealthRecoverTime) {
        this.lastHealthRecoverTime = lastHealthRecoverTime;
    }

    public long getLastManaRecoverTime() {
        return lastManaRecoverTime;
    }

    public void setLastManaRecoverTime(long lastManaRecoverTime) {
        this.lastManaRecoverTime = lastManaRecoverTime;
    }

    public double getHealthRecoverRate() {
        return healthRecoverRate;
    }

    public void setHealthRecoverRate(double healthRecoverRate) {
        this.healthRecoverRate = healthRecoverRate;
    }

    public double getManaRecoverRate() {
        return manaRecoverRate;
    }

    public void setManaRecoverRate(double manaRecoverRate) {
        this.manaRecoverRate = manaRecoverRate;
    }

    public long getHealthRecoverDelay() {
        return healthRecoverDelay;
    }

    public void setHealthRecoverDelay(long healthRecoverDelay) {
        this.healthRecoverDelay = Math.max(0, healthRecoverDelay);
    }

    public long getManaRecoverDelay() {
        return manaRecoverDelay;
    }

    public void setManaRecoverDelay(long manaRecoverDelay) {
        this.manaRecoverDelay = Math.max(0, manaRecoverDelay);
    }

    /**
     * 构造函数
     */
    public GameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed) {
        this(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed, null);
    }

    public GameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed,
        BattleUnitContext battleSession) {
        super(objectId, objectType, camp);
        this.battleSession = battleSession;
        this.maxHealth = maxHealth;
        this.currentHealth = maxHealth;
        this.maxMana = maxMana;
        this.currentMana = maxMana;
        this.attack = attack;
        this.defense = defense;
        movement.speed = speed;
        this.criticalRate = 0.0;

        this.alive = true;
        this.dead = false;
        movement.underControl = false;
        this.deathTime = 0;

        this.reliving = false;
        this.reliveEndTimeMillis = 0;

        movement.moving = false;

        movement.moveSpeed = speed;

        this.currentTarget = null;
        this.totalDamageDealt = 0;
        this.totalDamageReceived = 0;
        this.killCount = 0;
        this.deathCount = 0;

        this.listeners = new ArrayList<>();

        // 初始化Buff管理器
        this.buffManager = new com.gzc.just.play.last.war.sceneserver.buff.BuffManager(this,
            battleSession != null ? battleSession.getEffectFactory()
                : new com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory());

        long now = System.currentTimeMillis();
        this.lastHealthRecoverTime = now;
        this.lastManaRecoverTime = now;
        this.lastDamageTakenTimeMillis = now;
        this.lastManaConsumeTimeMillis = now;
        this.healthRecoverRate = 1.0;  // 每秒1点
        this.manaRecoverRate = 1.0;    // 每秒1点
    }

    /**
     * 初始化单位
     */
    @Override
    public void initialize() {
        LOGGER.info("Initialized GameUnit: {}", getObjectId());
        this.alive = true;
        this.dead = false;
        this.currentHealth = maxHealth;
        this.currentMana = maxMana;
        this.activate();
    }

    /**
     * 销毁单位
     */
    @Override
    public void destroy() {
        LOGGER.info("Destroyed GameUnit: {}", getObjectId());
        this.alive = false;
        this.dead = true;
        this.listeners.clear();
        this.deactivate();
    }

    /**
     * 处理心跳（对齐 C++ CSSGameUnit::OnHeartBeat()）
     * <p>C++ 逻辑：检查生命周期 → 检查死亡状态 → 检查异常状态 → 调用 m_pAI->HeartBeat()
     * <p>Java 实现：恢复逻辑 → 移动逻辑 → 死亡检查（AI 逻辑移到 NPC.onHeartBeat() 中）
     */
    @Override
    public void onHeartBeat(long currentTime, long deltaTime) {
        // 对齐 C++ CSSGameUnit::OnGameUnitHeartBeat（SSGameUnit.cpp:83-89）：死亡单位也要走死亡分支，
        // 英雄的「到期自动复活」就挂在这里；直接 return 会让 checkDeadState 永远没有入口。
        if (!isAlive() || !alive) {
            getCombatAccess().checkDeadState(this);
            return;
        }

        // 处理恢复
        recoverHealth(currentTime, deltaTime);
        recoverMana(currentTime, deltaTime);

        // 处理移动
        if (movement.moving) {
            getMovementAccess().updateMove(this, currentTime, deltaTime);
        }

        // 检查死亡状态
        getCombatAccess().checkDeadState(this);
    }

    // ==================== 受击记录（机器人 AI：BeHurted 80013） ====================

    private static int classifyHurtSourceType(GameUnit attacker) {
        if (attacker == null) {
            return 1;
        }
        if (attacker.isSoldier()) {
            return 2;
        }
        if (attacker.isHero()) {
            return 3;
        }
        if (attacker
            .getObjectType() == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.BUILDING) {
            return 4;
        }
        return 1;
    }

    /** 记录受击样本供机器人 AI 判定，由 battle/combat 的 service 调用。 */
    public void recordDamageTakenForRobotAi(int actualDamage, GameUnit attacker, long nowMillis) {
        if (actualDamage <= 0) {
            return;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }

        int sourceType = classifyHurtSourceType(attacker);
        long attackerGuid = (attacker != null) ? Math.max(0L, attacker.getObjectId()) : 0L;

        synchronized (hurtRecordLock) {
            int idx = hurtRecordPos++ & (hurtTimesMillis.length - 1);
            hurtTimesMillis[idx] = nowMillis;
            hurtAmounts[idx] = actualDamage;
            hurtSourceTypes[idx] = sourceType;
            hurtAttackerObjGuids[idx] = attackerGuid;
        }

    }

    /**
     * 统计指定时间窗内的受击总量（用于 RobotAICfg 80013 BeHurted 条件）。
     *
     * @param windowMs 时间窗（ms）
     * @param sourceFilter 伤害来源过滤：1 任意 / 2 兵 / 3 英雄 / 4 建筑
     * @param nowMillis 当前时间（ms）
     */
    public int sumDamageTakenForRobotAi(long windowMs, int sourceFilter, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }

        long from = nowMillis - windowMs;
        int sum = 0;

        synchronized (hurtRecordLock) {
            for (int i = 0; i < hurtTimesMillis.length; i++) {
                long t = hurtTimesMillis[i];
                if (t <= 0 || t < from || t > nowMillis) {
                    continue;
                }

                int st = hurtSourceTypes[i];
                if (sourceFilter != 1 && st != sourceFilter) {
                    continue;
                }

                int v = hurtAmounts[i];
                if (v > 0) {
                    sum += v;
                }
            }
        }

        return sum;
    }

    /**
     * 获取时间窗内“英雄来源伤害”的攻击者 GUID 集合（用于 RobotAICfg 80020/80021）。
     */
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(long windowMs, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }

        long from = nowMillis - windowMs;
        Set<Long> result = new HashSet<>();

        synchronized (hurtRecordLock) {
            for (int i = 0; i < hurtTimesMillis.length; i++) {
                long t = hurtTimesMillis[i];
                if (t <= 0 || t < from || t > nowMillis) {
                    continue;
                }
                if (hurtSourceTypes[i] != 3) {
                    continue;
                }
                long guid = hurtAttackerObjGuids[i];
                if (guid > 0) {
                    result.add(guid);
                }
            }
        }

        return result;
    }

    /**
     * 获取时间窗内的最近伤害来源对象 GUID 集合（用于助攻结算）。
     */
    public Set<Long> getRecentAttackerObjGuidsForAssist(long windowMs, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }

        long from = nowMillis - windowMs;
        Set<Long> result = new HashSet<>();

        synchronized (hurtRecordLock) {
            for (int i = 0; i < hurtTimesMillis.length; i++) {
                long t = hurtTimesMillis[i];
                if (t <= 0 || t < from || t > nowMillis) {
                    continue;
                }
                long guid = hurtAttackerObjGuids[i];
                if (guid > 0) {
                    result.add(guid);
                }
            }
        }

        return result;
    }

    /**
     * 清空最近受击记录，避免跨死亡/复活周期串脏数据。
     */
    public void clearRecentDamageTakenRecords() {
        synchronized (hurtRecordLock) {
            java.util.Arrays.fill(hurtTimesMillis, 0L);
            java.util.Arrays.fill(hurtAmounts, 0);
            java.util.Arrays.fill(hurtSourceTypes, 0);
            java.util.Arrays.fill(hurtAttackerObjGuids, 0L);
            hurtRecordPos = 0;
        }
    }

    // ==================== 护盾（吸收伤害） ====================

    public int getShieldValue() {
        updateShieldState(System.currentTimeMillis());
        return shieldValue;
    }

    /**
     * 读取护盾原始值（不触发过期刷新），供 battle/combat 的 service 在伤害计算链内使用。
     * 计算链自己按传入的战斗时间调用 updateShieldState，避免 getShieldValue 的系统时间副作用。
     */
    public int getShieldValueRaw() {
        return shieldValue;
    }

    public boolean hasShield() {
        updateShieldState(System.currentTimeMillis());
        return shieldValue > 0;
    }

    /** 刷新护盾过期状态，由 battle/combat 的 service 调用。 */
    public void updateShieldState(long currentTimeMillis) {
        if (shieldValue <= 0) {
            shieldValue = 0;
            shieldExpireTimeMillis = 0;
            return;
        }
        if (shieldExpireTimeMillis > 0 && shieldExpireTimeMillis != Long.MAX_VALUE
            && currentTimeMillis >= shieldExpireTimeMillis) {
            shieldValue = 0;
            shieldExpireTimeMillis = 0;
        }
    }

    public boolean isReliving() {
        return reliving;
    }

    /** 设置回生态标记，由 battle/combat 的 service 写入。 */
    public void setReliving(boolean reliving) {
        this.reliving = reliving;
    }

    /**
     * 取攻击距离（对齐 C++ GetFPData(eEffectCAte_AttackDist)）。
     *
     * @return 攻击距离；未配置时为 0
     */
    public int getAttackDist() {
        return attackDist;
    }

    /**
     * 设置攻击距离，由入场时按单位配置写入。
     *
     * @param attackDist 攻击距离
     */
    public void setAttackDist(int attackDist) {
        this.attackDist = Math.max(0, attackDist);
    }

    public long getReliveEndTimeMillis() {
        return reliveEndTimeMillis;
    }

    /** 设置回生到期时间，由 battle/combat 的 service 写入。 */
    public void setReliveEndTimeMillis(long reliveEndTimeMillis) {
        this.reliveEndTimeMillis = reliveEndTimeMillis;
    }

    /** 读取移动模式，由 battle/move 的 service 使用。 */
    public MoveMode getMoveMode() {
        return movement.moveMode;
    }

    /** 设置移动模式，由 battle/move 的 service 写入。 */
    public void setMoveMode(MoveMode moveMode) {
        movement.moveMode = moveMode;
    }

    /** 设置是否存在移动目标点，由 battle/move 的 service 写入。 */
    public void setHasMoveTarget(boolean hasMoveTarget) {
        movement.hasMoveTarget = hasMoveTarget;
    }

    /** 设置 FORCE 位移到期时间，由 battle/move 的 service 写入。 */
    public void setForceMoveEndTimeMillis(long forceMoveEndTimeMillis) {
        movement.forceMoveEndTimeMillis = forceMoveEndTimeMillis;
    }

    /** 设置 FORCE 位移速度，由 battle/move 的 service 写入。 */
    public void setForceMoveSpeed(double forceMoveSpeed) {
        movement.forceMoveSpeed = forceMoveSpeed;
    }

    /** 读取 FORCE 位移是否检测碰撞，由 battle/move 的 service 使用。 */
    public boolean isForceMoveImpact() {
        return movement.forceMoveImpact;
    }

    /** 设置 FORCE 位移是否检测碰撞，由 battle/move 的 service 写入。 */
    public void setForceMoveImpact(boolean forceMoveImpact) {
        movement.forceMoveImpact = forceMoveImpact;
    }

    /** 设置移动路径，由 battle/move 的 service 写入。 */
    public void setMovePath(java.util.List<WorldPoint> movePath) {
        movement.movePath = movePath;
    }

    /** 设置移动路径索引，由 battle/move 的 service 写入。 */
    public void setMovePathIndex(int movePathIndex) {
        movement.movePathIndex = movePathIndex;
    }

    /** 读取 FORCE 位移 effectId，由 battle/move 的 service 使用。 */
    public int getForceMoveEffectId() {
        return movement.forceMoveEffectId;
    }

    /** 设置 FORCE 位移 effectId，由 battle/move 的 service 写入。 */
    public void setForceMoveEffectId(int forceMoveEffectId) {
        movement.forceMoveEffectId = forceMoveEffectId;
    }

    /** 读取 FORCE 位移 holder，由 battle/move 的 service 使用。 */
    public MoveHolder getMoveHolder() {
        return movement.moveHolder;
    }

    /** 设置 FORCE 位移 holder，由 battle/move 的 service 写入。 */
    public void setMoveHolder(MoveHolder moveHolder) {
        movement.moveHolder = moveHolder;
    }

    /** 读取 FORCE 位移是否已施加控制态，由 battle/move 的 service 使用。 */
    public boolean isForceMoveAppliedControl() {
        return movement.forceMoveAppliedControl;
    }

    /** 设置 FORCE 位移控制态标记，由 battle/move 的 service 写入。 */
    public void setForceMoveAppliedControl(boolean forceMoveAppliedControl) {
        movement.forceMoveAppliedControl = forceMoveAppliedControl;
    }

    /** 设置最近寻路失败时间，由 battle/move 的 service 写入。 */
    public void setLastPathFailStartTimeMillis(long lastPathFailStartTimeMillis) {
        movement.lastPathFailStartTimeMillis = lastPathFailStartTimeMillis;
    }

    /** 设置护盾值，由 battle/combat 的 service 写入。 */
    public void setShieldValue(int shieldValue) {
        this.shieldValue = shieldValue;
    }

    /** 设置护盾到期时间，由 battle/combat 的 service 写入。 */
    public void setShieldExpireTimeMillis(long shieldExpireTimeMillis) {
        this.shieldExpireTimeMillis = shieldExpireTimeMillis;
    }

    /** 设置最近受击时间，由 battle/combat 的 service 写入。 */
    public void setLastDamageTakenTimeMillis(long lastDamageTakenTimeMillis) {
        this.lastDamageTakenTimeMillis = lastDamageTakenTimeMillis;
    }

    /** 设置血量恢复累加器，由 battle/combat 的 service 写入。 */
    public void setHealthRecoverAccumulator(double healthRecoverAccumulator) {
        this.healthRecoverAccumulator = healthRecoverAccumulator;
    }

    /** 设置最近 HP 变化原因，由 battle/combat 的 service 写入。 */
    public void setLastHpChangeReason(GSToGC.HPMPChangeReason lastHpChangeReason) {
        this.lastHpChangeReason = lastHpChangeReason;
    }

    /** 设置最近 MP 变化原因，由 battle/combat 的 service 写入。 */
    public void setLastMpChangeReason(GSToGC.HPMPChangeReason lastMpChangeReason) {
        this.lastMpChangeReason = lastMpChangeReason;
    }

    /** 读取护盾到期时间（纯访问器，不触发过期刷新）。 */
    public long getShieldExpireTimeMillis() {
        return shieldExpireTimeMillis;
    }

    /** 设置最近耗魔时间，由 battle/combat 的 service 写入。 */
    public void setLastManaConsumeTimeMillis(long lastManaConsumeTimeMillis) {
        this.lastManaConsumeTimeMillis = lastManaConsumeTimeMillis;
    }

    /** 设置魔力恢复累加器，由 battle/combat 的 service 写入。 */
    public void setManaRecoverAccumulator(double manaRecoverAccumulator) {
        this.manaRecoverAccumulator = manaRecoverAccumulator;
    }

    public void setNavMap(GridNavMap navMap) {
        movement.navMap = navMap;
    }

    public GridNavMap getNavMap() {
        return movement.navMap;
    }

    public boolean canAttemptPathFind(long nowMillis) {
        return (nowMillis - movement.lastPathFailStartTimeMillis) >= UnitMovementState.PATHFIND_FAIL_THROTTLE_MS;
    }

    /**
     * 设置目标
     */
    public void setTarget(GameUnit target) {
        this.currentTarget = target;
        if (target != null) {
            LOGGER.debug("Unit {} set target to {}", getObjectId(), target.getObjectId());
        } else {
            LOGGER.debug("Unit {} cleared target", getObjectId());
        }
    }

    public long getCurrentAttackerObjGuid() {
        return currentAttackerObjGuid;
    }

    public void setCurrentAttackerObjGuid(long currentAttackerObjGuid) {
        this.currentAttackerObjGuid = Math.max(0, currentAttackerObjGuid);
    }

    public long getCurrentEnemyObjGuid() {
        return currentEnemyObjGuid;
    }

    public void setCurrentEnemyObjGuid(long currentEnemyObjGuid) {
        this.currentEnemyObjGuid = Math.max(0, currentEnemyObjGuid);
    }

    public com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason getLastHpChangeReason() {
        return lastHpChangeReason;
    }

    public com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason getLastMpChangeReason() {
        return lastMpChangeReason;
    }

    public com.gzc.just.play.last.war.sceneserver.skill.SkillState getSkillSyncState() {
        return skillSyncState;
    }

    public int getSkillSyncSkillId() {
        return skillSyncSkillId;
    }

    public long getSkillSyncTargetGuid() {
        return skillSyncTargetGuid;
    }

    public boolean isInSkillSyncState() {
        return skillSyncState != null && skillSyncState.isRunning();
    }

    /**
     * 更新技能态快照：用于对齐 C++ `SyncState` 的 Prepare/Releasing/Using/Lasting 下行。
     */
    public void setSkillSyncState(com.gzc.just.play.last.war.sceneserver.skill.SkillState state, int skillId,
        long targetGuid) {
        if (state == null || !state.isRunning()) {
            this.skillSyncState = com.gzc.just.play.last.war.sceneserver.skill.SkillState.FREE;
            this.skillSyncSkillId = 0;
            this.skillSyncTargetGuid = 0;
            return;
        }
        this.skillSyncState = state;
        this.skillSyncSkillId = Math.max(0, skillId);
        this.skillSyncTargetGuid = Math.max(0, targetGuid);
    }

    public void clearSkillSyncState() {
        setSkillSyncState(com.gzc.just.play.last.war.sceneserver.skill.SkillState.FREE, 0, 0);
    }

    /**
     * 加入击杀统计
     */
    public void addKill(GameUnit victim) {
        this.killCount++;
        LOGGER.debug("Unit {} killed {}, total kills: {}", getObjectId(), victim.getObjectId(), killCount);
        notifyKillAchieved(victim);
    }

    /** 记录击杀，由 battle/combat 的 service 调用。 */
    public void recordKillIfNeeded(GameUnit attacker, int beforeHp, boolean died) {
        if (!died || beforeHp <= 0 || attacker == null || attacker == this) {
            return;
        }
        attacker.addKill(this);
    }

    /**
     * 是否为英雄
     */
    public boolean isHero() {
        return false;
    }

    /**
     * 是否为NPC
     */
    public boolean isNPC() {
        return false;
    }

    /**
     * 是否为士兵
     */
    public boolean isSoldier() {
        return false;
    }

    /**
     * 添加监听器
     */
    public void addListener(GameUnitListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * 移除监听器
     */
    public void removeListener(GameUnitListener listener) {
        listeners.remove(listener);
    }

    // 内部方法

    /**
     * 生命值自动恢复
     */
    private void recoverHealth(long currentTime, long deltaTime) {
        if (currentHealth >= maxHealth) {
            return;
        }
        if (healthRecoverRate <= 0 || deltaTime <= 0) {
            return;
        }

        // 受伤后延迟恢复：达到延迟前不累积、不恢复。
        if (healthRecoverDelay > 0 && lastDamageTakenTimeMillis > 0) {
            long sinceDamage = currentTime - lastDamageTakenTimeMillis;
            if (sinceDamage < healthRecoverDelay) {
                return;
            }
        }

        healthRecoverAccumulator += healthRecoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) healthRecoverAccumulator;
        if (recoverAmount > 0) {
            getCombatAccess().restoreHealth(this, recoverAmount);
            healthRecoverAccumulator -= recoverAmount;
            lastHealthRecoverTime = currentTime;
        }
    }

    /**
     * 魔力自动恢复
     */
    private void recoverMana(long currentTime, long deltaTime) {
        if (currentMana >= maxMana) {
            return;
        }
        if (manaRecoverRate <= 0 || deltaTime <= 0) {
            return;
        }

        // 消耗后延迟恢复：达到延迟前不累积、不恢复。
        if (manaRecoverDelay > 0 && lastManaConsumeTimeMillis > 0) {
            long sinceConsume = currentTime - lastManaConsumeTimeMillis;
            if (sinceConsume < manaRecoverDelay) {
                return;
            }
        }

        manaRecoverAccumulator += manaRecoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) manaRecoverAccumulator;
        if (recoverAmount > 0) {
            getCombatAccess().restoreMana(this, recoverAmount);
            manaRecoverAccumulator -= recoverAmount;
            lastManaRecoverTime = currentTime;
        }
    }

    /**
     * 检查死亡状态
     */
    // 通知方法

    /** 派发受击事件，由 battle/combat 的 service 调用。 */
    public void notifyDamageTaken(int damage) {
        listeners.forEach(listener -> listener.onDamageTaken(this, damage));
    }

    /** 派发治疗事件，由 battle/combat 的 service 调用。 */
    public void notifyHealthRestored(int amount) {
        listeners.forEach(listener -> listener.onHealthRestored(this, amount));
    }

    /** 派发魔力变化事件，由 battle/combat 的 service 调用。 */
    public void notifyManaRestored(int amount) {
        listeners.forEach(listener -> listener.onManaRestored(this, amount));
    }

    /** 派发死亡事件，由 battle/combat 的 service 调用。 */
    public void notifyDead(GameUnit killer) {
        listeners.forEach(listener -> listener.onDead(this, killer));
    }

    /** 派发复活事件，由 battle/combat 的 service 调用。 */
    public void notifyRevived() {
        listeners.forEach(listener -> listener.onRevived(this));
    }

    /** 派发移动事件，由 battle/move 的 service 调用。 */
    public void notifyMoved() {
        listeners.forEach(listener -> listener.onMoved(this));
    }

    private void notifyKillAchieved(GameUnit victim) {
        listeners.forEach(listener -> listener.onKillAchieved(this, victim));
    }

    /**
     * 获取属性值（用于通用属性访问）
     * @param type 属性类型
     * @return 属性值
     */
    public double getAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType type) {
        if (type == null) {
            return 0;
        }

        switch (type) {
            case ATTACK:
                return attack;
            case DEFENSE:
                return defense;
            case SPEED:
                return movement.speed;
            case MAX_HEALTH:
                return maxHealth;
            case CURRENT_HEALTH:
                return currentHealth;
            case HEALTH_RECOVER_RATE:
                return healthRecoverRate;
            case HEALTH_RECOVER_DELAY:
                return healthRecoverDelay;
            case MAX_MANA:
                return maxMana;
            case CURRENT_MANA:
                return currentMana;
            case MANA_RECOVER_RATE:
                return manaRecoverRate;
            case MANA_RECOVER_DELAY:
                return manaRecoverDelay;
            case CRITICAL_RATE:
                return criticalRate;
            case CRITICAL_DAMAGE:
                return critDamage;
            case DODGE_RATE:
                return dodgeRate;
            case DAMAGE_REDUCE_RATE:
                return damageReduceRate;
            case ARMOR_PENETRATION:
                return armorPenetration;
            case GOLD:
                // 这是一个占位符，实际的金币应该存储在其他地方
                return 0;
            default:
                return 0;
        }
    }

    /**
     * 修改属性值（用于通用属性修改）
     * @param type 属性类型
     * @param delta 变化量
     */
    public void modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType type, double delta) {
        if (type == null) {
            return;
        }

        switch (type) {
            case ATTACK:
                this.attack += delta;
                break;
            case DEFENSE:
                this.defense += delta;
                break;
            case SPEED:
                movement.speed += delta;
                break;
            case MAX_HEALTH:
                this.maxHealth = Math.max(1, (int) (maxHealth + delta));
                if (currentHealth > maxHealth) {
                    currentHealth = maxHealth;
                }
                break;
            case CURRENT_HEALTH:
                this.currentHealth = Math.max(0, Math.min(maxHealth, (int) (currentHealth + delta)));
                break;
            case HEALTH_RECOVER_RATE:
                this.healthRecoverRate = Math.max(0, healthRecoverRate + delta);
                break;
            case HEALTH_RECOVER_DELAY:
                this.healthRecoverDelay = Math.max(0, healthRecoverDelay + (long) delta);
                break;
            case MAX_MANA:
                this.maxMana = Math.max(0, (int) (maxMana + delta));
                if (currentMana > maxMana) {
                    currentMana = maxMana;
                }
                break;
            case CURRENT_MANA:
                this.currentMana = Math.max(0, Math.min(maxMana, (int) (currentMana + delta)));
                break;
            case MANA_RECOVER_RATE:
                this.manaRecoverRate = Math.max(0, manaRecoverRate + delta);
                break;
            case MANA_RECOVER_DELAY:
                this.manaRecoverDelay = Math.max(0, manaRecoverDelay + (long) delta);
                break;
            case CRITICAL_RATE:
                this.criticalRate = Math.max(0, Math.min(1, criticalRate + delta));
                break;
            case CRITICAL_DAMAGE:
                this.critDamage = Math.max(0, Math.min(100000, critDamage + (int) delta));
                break;
            case DODGE_RATE:
                this.dodgeRate = Math.max(0, Math.min(10000, dodgeRate + (int) delta));
                break;
            case DAMAGE_REDUCE_RATE:
                this.damageReduceRate = Math.max(0, Math.min(10000, damageReduceRate + (int) delta));
                break;
            case ARMOR_PENETRATION:
                this.armorPenetration = Math.max(0, armorPenetration + (int) delta);
                break;
            case GOLD:
                // 这是一个占位符，实际的金币应该存储在其他地方
                LOGGER.warn("Attempted to modify gold attribute in GameUnit, but it is not managed by this class");
                break;
            default:
                break;
        }
    }

    // ==================== 技能系统支持方法 ====================

    // Buff管理器
    private com.gzc.just.play.last.war.sceneserver.buff.BuffManager buffManager;

    /** 对齐 C++ `IfInvisible()`：除 BuffType.STEALTH 外，允许其它运行时来源统一叠加“不可见”状态。 */
    private int sightInvisibleCounter = 0;

    /** 最小反隐落点：当 watcher 自身具备该计数时，可继续对隐身目标走正常距离/Light 判定。 */
    private int sightRevealCounter = 0;

    // 扩展属性（用于技能系统）

    private int physicalAttack = 100;       // 物理攻击力

    private int magicAttack = 100;          // 魔法攻击力

    private int physicalDefense = 20;       // 物理防御力

    private int magicDefense = 20;          // 魔法防御力

    private int attackSpeed = 100;          // 攻击速度

    /** 冷却缩减（千分比 0..1000，对齐 C++ eEffectCate_CooldownReduce）。 */
    private int cooldownReducePermille = 0;

    /**
     * 生命偷取（千分比，permille）。
     * <p>
     * 对齐 C++ `PhySuckBlood`：吸血量 = hurtValue * permille / 1000，并按 float->int 向 0 截断。
     */
    private float lifeSteal = 0.0f;

    /**
     * 法术吸血（千分比，permille）。
     * <p>
     * 对齐 C++ `MagicSuckBlood`。
     */
    private float spellVamp = 0.0f;

    private int critRate = 500;             // 暴击率（万分比）

    private int critDamage = 2000;          // 暴击伤害（万分比）

    private int dodgeRate = 0;              // 闪避率（万分比）

    private int armorPenetration = 0;        // 护甲穿透（平值，对齐 C++ PhyPassNum 的最小实现）

    private int magicPenetration = 0;        // 法术穿透（平值，对齐 C++ MagicPassNum 的最小实现）

    /** 护甲穿透百分比（千分比，对齐 C++ PhyPassPercent；0..1000）。 */
    private int armorPenetrationPercentPermille = 0;

    /** 法术穿透百分比（千分比，对齐 C++ MagicPassPercent；0..1000）。 */
    private int magicPenetrationPercentPermille = 0;

    /** 全局伤害减免率（万分比）。 */
    private int damageReduceRate = 0;

    /** 分类型伤害减免：用于对齐 C++ ApplyHurt 的 (ReduceNum + ReducePercent) 语义。 */
    private int physicalDamageReduceNum = 0;

    private int physicalDamageReduceRate = 0; // 万分比

    private int magicDamageReduceNum = 0;

    private int magicDamageReduceRate = 0;    // 万分比

    private int trueDamageReduceNum = 0;

    private int trueDamageReduceRate = 0;     // 万分比

    // 控制状态

    private boolean stunned = false;        // 眩晕

    private boolean silenced = false;       // 沉默

    private boolean rooted = false;         // 定身

    private boolean blinded = false;        // 致盲

    private boolean disarmed = false;       // 缴械（禁止普攻）

    private long stunEndTime = 0;

    private long silenceEndTime = 0;

    private long rootEndTime = 0;

    private long blindEndTime = 0;

    private long disarmEndTime = 0;

    /**
     * 检查是否为敌人
     */
    public boolean isEnemy(GameUnit other) {
        if (other == null) {
            return false;
        }
        return GameObjectCamp.isEnemy(this.getCamp(), other.getCamp());
    }

    /**
     * 检查是否为友军
     */
    public boolean isAlly(GameUnit other) {
        if (other == null) {
            return false;
        }
        return GameObjectCamp.isAlly(this.getCamp(), other.getCamp());
    }

    /**
     * 获取物理攻击力
     */
    public int getPhysicalAttack() {
        return physicalAttack;
    }

    /**
     * 获取魔法攻击力
     */
    public int getMagicAttack() {
        return magicAttack;
    }

    /**
     * 获取生命偷取（千分比 permille；兼容旧接口）。
     */
    public float getLifeSteal() {
        return lifeSteal;
    }

    public int getLifeStealPermilleInt() {
        return com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath.truncToInt(lifeSteal);
    }

    /**
     * 获取法术吸血（千分比 permille；兼容旧接口）。
     */
    public float getSpellVamp() {
        return spellVamp;
    }

    public int getSpellVampPermilleInt() {
        return com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath.truncToInt(spellVamp);
    }

    // 属性修改方法（用于Buff/Debuff）
    public void addPhysicalAttack(int value) {
        this.physicalAttack += value;
    }

    public void multiplyPhysicalAttack(float multiplier) {
        this.physicalAttack = Math.round(this.physicalAttack * multiplier);
    }

    public void addMagicAttack(int value) {
        this.magicAttack += value;
    }

    public void multiplyMagicAttack(float multiplier) {
        this.magicAttack = Math.round(this.magicAttack * multiplier);
    }

    public void addPhysicalDefense(int value) {
        this.physicalDefense += value;
    }

    public void multiplyPhysicalDefense(float multiplier) {
        this.physicalDefense = Math.round(this.physicalDefense * multiplier);
    }

    public void addMagicDefense(int value) {
        this.magicDefense += value;
    }

    public void multiplyMagicDefense(float multiplier) {
        this.magicDefense = Math.round(this.magicDefense * multiplier);
    }

    public void addMoveSpeed(int value) {
        movement.moveSpeed += value;
    }

    public void multiplyMoveSpeed(float multiplier) {
        movement.moveSpeed *= multiplier;
    }

    public void addAttackSpeed(int value) {
        setAttackSpeed(this.attackSpeed + value);
    }

    public void multiplyAttackSpeed(float multiplier) {
        setAttackSpeed(Math.round(this.attackSpeed * multiplier));
    }

    private void notifyAttackSpeedChanged(int oldAttackSpeed, int newAttackSpeed) {
        if (oldAttackSpeed == newAttackSpeed) {
            return;
        }
        BattleUnitContext session = getSession();
        if (session == null) {
            return;
        }
        com.gzc.just.play.last.war.sceneserver.skill.SkillManager skillManager = session.getSkillManager(getObjectId());
        if (skillManager == null) {
            return;
        }
        long currentTime = session.getCurrentBattleTimeMillis();
        if (currentTime <= 0L) {
            currentTime = System.currentTimeMillis();
        }
        skillManager.onOwnerAttackSpeedChanged(oldAttackSpeed, newAttackSpeed, currentTime);
    }

    public int getCooldownReducePermille() {

        return cooldownReducePermille;
    }

    public void setCooldownReducePermille(int cooldownReducePermille) {
        this.cooldownReducePermille = Math.max(0, Math.min(1000, cooldownReducePermille));
    }

    public void addCooldownReducePermille(int deltaPermille) {
        setCooldownReducePermille(this.cooldownReducePermille + deltaPermille);
    }

    // 控制效果应用方法
    public void applyStun(int duration) {
        this.stunned = true;
        this.stunEndTime = System.currentTimeMillis() + duration;
    }

    public void applySilence(int duration) {
        this.silenced = true;
        this.silenceEndTime = System.currentTimeMillis() + duration;
    }

    public void applySlow(int duration, float slowPercent) {
        // 减速效果通过修改移动速度实现
        multiplyMoveSpeed(1.0f - slowPercent);
        // 这里应该记录减速效果，以便在持续时间结束后恢复
    }

    public void applyRoot(int duration) {
        this.rooted = true;
        this.rootEndTime = System.currentTimeMillis() + duration;
    }

    public void applyBlind(int duration) {
        this.blinded = true;
        this.blindEndTime = System.currentTimeMillis() + duration;
    }

    public void applyDisarm(int duration) {
        this.disarmed = true;
        this.disarmEndTime = System.currentTimeMillis() + duration;
    }

    // 控制状态检查方法
    public boolean isStunned() {
        if (stunned && System.currentTimeMillis() >= stunEndTime) {
            stunned = false;
        }
        return stunned;
    }

    public boolean isSilenced() {
        if (silenced && System.currentTimeMillis() >= silenceEndTime) {
            silenced = false;
        }
        return silenced;
    }

    public boolean isRooted() {
        if (rooted && System.currentTimeMillis() >= rootEndTime) {
            rooted = false;
        }
        return rooted;
    }

    public boolean isBlinded() {
        if (blinded && System.currentTimeMillis() >= blindEndTime) {
            blinded = false;
        }
        return blinded;
    }

    public boolean isDisarmed() {
        if (disarmed && System.currentTimeMillis() >= disarmEndTime) {
            disarmed = false;
        }
        return disarmed;
    }

    // 设置控制状态的方法
    public void setStunned(boolean stunned, long endTime) {
        this.stunned = stunned;
        this.stunEndTime = endTime;
    }

    public void setSilenced(boolean silenced, long endTime) {
        this.silenced = silenced;
        this.silenceEndTime = endTime;
    }

    public void setRooted(boolean rooted, long endTime) {
        this.rooted = rooted;
        this.rootEndTime = endTime;
    }

    public void setBlinded(boolean blinded, long endTime) {
        this.blinded = blinded;
        this.blindEndTime = endTime;
    }

    public void setDisarmed(boolean disarmed, long endTime) {
        this.disarmed = disarmed;
        this.disarmEndTime = endTime;
    }

    // Getter方法
    public int getPhysicalDefense() {
        return physicalDefense;
    }

    public int getMagicDefense() {
        return magicDefense;
    }

    public int getAttackSpeed() {
        return attackSpeed;
    }

    public int getCritRate() {
        return critRate;
    }

    public int getCritDamage() {
        return critDamage;
    }

    public int getDodgeRate() {
        return dodgeRate;
    }

    public int getArmorPenetration() {
        return armorPenetration;
    }

    public int getMagicPenetration() {
        return magicPenetration;
    }

    public int getArmorPenetrationPercentPermille() {
        return armorPenetrationPercentPermille;
    }

    public int getMagicPenetrationPercentPermille() {
        return magicPenetrationPercentPermille;
    }

    public int getDamageReduceRate() {
        return damageReduceRate;
    }

    public int getPhysicalDamageReduceNum() {
        return physicalDamageReduceNum;
    }

    public int getPhysicalDamageReduceRate() {
        return physicalDamageReduceRate;
    }

    public int getMagicDamageReduceNum() {
        return magicDamageReduceNum;
    }

    public int getMagicDamageReduceRate() {
        return magicDamageReduceRate;
    }

    public int getTrueDamageReduceNum() {
        return trueDamageReduceNum;
    }

    public int getTrueDamageReduceRate() {
        return trueDamageReduceRate;
    }

    // Setter方法

    public void setPhysicalAttack(int physicalAttack) {
        this.physicalAttack = physicalAttack;
    }

    public void setMagicAttack(int magicAttack) {
        this.magicAttack = magicAttack;
    }

    public void setPhysicalDefense(int physicalDefense) {
        this.physicalDefense = physicalDefense;
    }

    public void setMagicDefense(int magicDefense) {
        this.magicDefense = magicDefense;
    }

    public void setAttackSpeed(int attackSpeed) {
        int oldAttackSpeed = this.attackSpeed;
        this.attackSpeed = attackSpeed;
        notifyAttackSpeedChanged(oldAttackSpeed, this.attackSpeed);
    }

    /**
     * 设置生命偷取（千分比 permille）。
     * <p>
     * 兼容：若传入值在 [0,1]，则按“比例”自动转换为千分比（0.15 -> 150）。
     */
    public void setLifeSteal(float lifeSteal) {
        this.lifeSteal = normalizePermille(lifeSteal);
    }

    /**
     * 设置法术吸血（千分比 permille）。
     * <p>
     * 兼容：若传入值在 [0,1]，则按“比例”自动转换为千分比。
     */
    public void setSpellVamp(float spellVamp) {
        this.spellVamp = normalizePermille(spellVamp);
    }

    private static float normalizePermille(float v) {
        if (v <= 1.0f && v >= 0.0f) {
            v = v * 1000.0f;
        }
        if (v < 0.0f) {
            return 0.0f;
        }
        if (v > 1000.0f) {
            return 1000.0f;
        }
        return v;
    }

    public void setCritRate(int critRate) {
        this.critRate = Math.max(0, Math.min(10000, critRate));
        this.criticalRate = this.critRate / 10000.0;
    }

    public void setCritDamage(int critDamage) {
        this.critDamage = Math.max(0, critDamage);
    }

    public void setDodgeRate(int dodgeRate) {
        this.dodgeRate = dodgeRate;
    }

    public void setArmorPenetration(int armorPenetration) {
        this.armorPenetration = Math.max(0, armorPenetration);
    }

    public void setMagicPenetration(int magicPenetration) {
        this.magicPenetration = Math.max(0, magicPenetration);
    }

    public void setArmorPenetrationPercentPermille(int armorPenetrationPercentPermille) {
        this.armorPenetrationPercentPermille = Math.max(0, Math.min(1000, armorPenetrationPercentPermille));
    }

    public void setMagicPenetrationPercentPermille(int magicPenetrationPercentPermille) {
        this.magicPenetrationPercentPermille = Math.max(0, Math.min(1000, magicPenetrationPercentPermille));
    }

    public void setDamageReduceRate(int damageReduceRate) {
        this.damageReduceRate = Math.max(0, Math.min(10000, damageReduceRate));
    }

    public void setPhysicalDamageReduceNum(int physicalDamageReduceNum) {
        this.physicalDamageReduceNum = Math.max(0, physicalDamageReduceNum);
    }

    public void setPhysicalDamageReduceRate(int physicalDamageReduceRate) {
        this.physicalDamageReduceRate = Math.max(0, Math.min(10000, physicalDamageReduceRate));
    }

    public void setMagicDamageReduceNum(int magicDamageReduceNum) {
        this.magicDamageReduceNum = Math.max(0, magicDamageReduceNum);
    }

    public void setMagicDamageReduceRate(int magicDamageReduceRate) {
        this.magicDamageReduceRate = Math.max(0, Math.min(10000, magicDamageReduceRate));
    }

    public void setTrueDamageReduceNum(int trueDamageReduceNum) {
        this.trueDamageReduceNum = Math.max(0, trueDamageReduceNum);
    }

    public void setTrueDamageReduceRate(int trueDamageReduceRate) {
        this.trueDamageReduceRate = Math.max(0, Math.min(10000, trueDamageReduceRate));
    }

    /**
     * 对齐 C++ `IfInvisible()` 的统一入口：
     * - `BuffType.STEALTH` 仍作为当前最小闭环来源；
     * - 额外的运行时隐身来源统一落到 `sightInvisibleCounter`，避免可见性规则散落在 SightSystem。
     */
    public boolean isInvisibleForSight() {
        return sightInvisibleCounter > 0 || hasBuffType(EffectConfig.BuffType.STEALTH);
    }

    /** 最小反隐落点：显式开启后，watcher 可对隐身目标继续走正常距离/Light 判定。 */
    public boolean canRevealInvisibleForSight() {
        return sightRevealCounter > 0;
    }

    public int getSightInvisibleCounter() {
        return sightInvisibleCounter;
    }

    public void setSightInvisibleCounter(int sightInvisibleCounter) {
        this.sightInvisibleCounter = Math.max(0, sightInvisibleCounter);
    }

    public void addSightInvisibleCounter(int delta) {
        setSightInvisibleCounter(this.sightInvisibleCounter + delta);
    }

    public int getSightRevealCounter() {
        return sightRevealCounter;
    }

    public void setSightRevealCounter(int sightRevealCounter) {
        this.sightRevealCounter = Math.max(0, sightRevealCounter);
    }

    public void addSightRevealCounter(int delta) {
        setSightRevealCounter(this.sightRevealCounter + delta);
    }

    public boolean hasBuffType(EffectConfig.BuffType buffType) {
        return buffManager != null && buffManager.hasBuffType(buffType);
    }

    /**
     * 获取Buff管理器
     */
    public com.gzc.just.play.last.war.sceneserver.buff.BuffManager getBuffManager() {
        return buffManager;
    }

    /**
     * 心跳更新（包含Buff更新）
     */
    public void heartBeat(long currentTime, int tickSpan) {
        // 更新Buff管理器
        if (buffManager != null) {
            buffManager.heartBeat(currentTime, tickSpan);
        }

        // 护盾过期清理（与 battle tick 同步）
        updateShieldState(currentTime);

        // 更新控制状态（使用 battle tick 的 currentTime）
        updateControlStates(currentTime);
    }

    /**
     * 更新控制状态
     */
    private void updateControlStates(long currentTime) {
        if (stunned && currentTime >= stunEndTime) {
            stunned = false;
        }
        if (silenced && currentTime >= silenceEndTime) {
            silenced = false;
        }
        if (rooted && currentTime >= rootEndTime) {
            rooted = false;
        }
        if (blinded && currentTime >= blindEndTime) {
            blinded = false;
        }

        // 对齐 C++：被控/眩晕/定身期间，强制进入 Free（停止自主移动）；FORCE 位移不在此处中断。
        if (movement.moving && movement.moveMode != MoveMode.FORCE) {
            if (movement.underControl || stunned || rooted) {
                getMovementAccess().stopMove(this, false);
            }
        }
    }

    @Override
    public String toString() {
        return String.format("GameUnit{id=%d, type=%s, camp=%s, hp=%d/%d, alive=%b, dead=%b, kill=%d, death=%d}",
            getObjectId(), getObjectType(), getCamp(), currentHealth, maxHealth, alive, dead, killCount, deathCount);
    }

    // ===== 位置相关方法 =====

    /**
     * 获取X坐标
     */
    public float getX() {
        return (float) getPosX();
    }

    /**
     * 获取Y坐标
     */
    public float getY() {
        return (float) getPosY();
    }

    /**
     * 获取Z坐标
     */
    public float getZ() {
        return (float) getPosZ();
    }

    /**
     * 获取朝向角度（弧度值）
     */
    public float getDirectionAngle() {
        Vector3 dir = super.getDirection();
        if (dir == null) {
            return 0.0f;
        }
        return (float) Math.atan2(dir.z, dir.x);
    }

    /**
     * 获取当前血量百分比
     */
    public float getHpPercent() {
        if (maxHealth <= 0) {
            return 0.0f;
        }
        return (float) currentHealth / maxHealth;
    }

    /**
     * 检查是否在指定范围内
     */
    public boolean isInRange(GameUnit other, float range) {
        if (other == null) {
            return false;
        }
        return getDistance(other) <= range;
    }
}

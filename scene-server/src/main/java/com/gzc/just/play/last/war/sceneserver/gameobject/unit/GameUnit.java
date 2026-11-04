package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AIController;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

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

    private double speed;               // 速度

    private double criticalRate;        // 暴击率（0-1）

    // 状态
    private boolean alive;              // 是否活着

    private boolean dead;               // 是否已死亡

    private boolean underControl;       // 是否被控制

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

    // 移动

    private boolean moving;             // 是否正在移动

    private double moveSpeed;           // 移动速度

    /** battle 注入的导航网格（用于移动阶段静态阻挡预检）。 */
    private transient GridNavMap navMap;

    /**
     * 对齐 C++ AskStartMoveToTar：同一单位寻路失败后的最短重试间隔（150ms）。
     * <p>
     * 说明：Java 的 A* 计算发生在输入处理链路（MoveTar），这里仅存时间戳供节流判断。
     */
    private static final long PATHFIND_FAIL_THROTTLE_MS = 150;

    private long lastPathFailStartTimeMillis = 0;

    /**
     * 移动边界 SHALL 由导航地图决定（C++ 里越界等价于“区域不存在”= 阻挡），
     * 不能再写死成小的常量：英雄出生点来自 {@code SS_HeroBirthConfig.xml}（如 7269 / 10018），
     * 早先写死的 ±2000 会把它们判成界外并 clamp 回边界，表现为“一移动就跳到地图外然后卡死”。
     */
    private double mapMinX() {
        return navMap != null ? navMap.getOriginX() : GridNavMap.FALLBACK_ORIGIN_X;
    }

    private double mapMaxX() {
        return navMap != null ? navMap.getMaxWorldX() : GridNavMap.FALLBACK_WORLD_MAX_X;
    }

    private double mapMinZ() {
        return navMap != null ? navMap.getOriginZ() : GridNavMap.FALLBACK_ORIGIN_Z;
    }

    private double mapMaxZ() {
        return navMap != null ? navMap.getMaxWorldZ() : GridNavMap.FALLBACK_WORLD_MAX_Z;
    }

    private enum MoveMode {
        NONE, DIR, TARGET, FORCE
    }

    private transient MoveMode moveMode = MoveMode.NONE;

    private boolean hasMoveTarget = false;

    private double moveTargetX;

    private double moveTargetZ;

    /**
     * A* 路径点（世界坐标，x/z）。
     * <p>
     * 说明：该字段是“寻路基础设施”的最小落点，用于把 A* 的格子路径转成可逐段推进的 waypoint。
     * 目前仅在 MoveTar（目标点移动）时使用；寻路失败则回退为直线追目标。
     */
    private transient java.util.List<WorldPoint> movePath;

    private transient int movePathIndex = 0;

    /** waypoint 认为到达的距离阈值（平方），用于推进到下一个路径点。 */
    private static final double PATH_WAYPOINT_REACH_DIST2 = 0.25; // 0.5m

    private long forceMoveEndTimeMillis = 0;

    private transient Vector3 forceMoveDirection = Vector3.ZERO;

    private double forceMoveSpeed = 0;

    /** ForceMove 是否做碰撞检测（对齐 C++ AskStartMoveForced 的 ifImpact）。 */
    private boolean forceMoveImpact = true;

    /**
     * 对齐 C++ MoveEffect 的 MoveHolder：用于在强制位移结束/被打断时回调持有者清理状态。
     * <p>
     * 当前 Java 侧仅做边界语义落点；具体技能效果对象可在后续移植中实现该接口。
     */
    public interface MoveHolder {
        void onForceMoveStopped(GameUnit unit, int effectId, boolean finished);
    }

    private transient MoveHolder moveHolder;

    /** 当前 FORCE 位移关联的技能/效果 ID（用于下行 stop 消息）。 */
    private int forceMoveEffectId = 0;

    /** FORCE 位移是否由本次强制位移进入 Controlled（用于结束时回收）。 */
    private boolean forceMoveAppliedControl = false;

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

    /** Tar 模式遇阻后的重寻路节流（避免同一单位每 tick 都跑 A*）。 */
    private static final long REPATH_THROTTLE_MS = 200;

    private long lastRepathAttemptTimeMillis = 0;

    private static final AStarPathFinder A_STAR = new AStarPathFinder();

    private static final AStarPathFinder.Options A_STAR_OPTIONS = createAStarOptions();

    private static AStarPathFinder.Options createAStarOptions() {
        AStarPathFinder.Options opt = new AStarPathFinder.Options();
        opt.maxExpandedNodes = 3000;
        opt.maxOpenSize = 200;
        opt.maxPathLength = 120;
        opt.nearTargetManhattanDist = 2;
        return opt;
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
        return speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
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
        return underControl;
    }

    public void setUnderControl(boolean underControl) {
        // 对齐 C++：如果“被控状态”被外部清掉，且当前正由 MoveEffect 持有 FORCE 位移，则视为位移被打断。
        if (!underControl && this.underControl && this.moveMode == MoveMode.FORCE && this.forceMoveAppliedControl) {
            stopMove(false);
        }
        this.underControl = underControl;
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
        return moving;
    }

    public void setMoving(boolean moving) {
        this.moving = moving;
    }

    public double getMoveSpeed() {
        return moveSpeed;
    }

    public void setMoveSpeed(double moveSpeed) {
        this.moveSpeed = moveSpeed;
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
        this.speed = speed;
        this.criticalRate = 0.0;

        this.alive = true;
        this.dead = false;
        this.underControl = false;
        this.deathTime = 0;

        this.reliving = false;
        this.reliveEndTimeMillis = 0;

        this.moving = false;

        this.moveSpeed = speed;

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
            checkDeadState();
            return;
        }

        // 处理恢复
        recoverHealth(currentTime, deltaTime);
        recoverMana(currentTime, deltaTime);

        // 处理移动
        if (moving) {
            updateMove(currentTime, deltaTime);
        }

        // 检查死亡状态
        checkDeadState();
    }

    /**
     * 受到伤害
     */
    public void takeDamage(int damage) {
        takeDamage(damage, null);
    }

    /**
     * 受到伤害（带攻击者信息）
     */
    public void takeDamage(int damage, GameUnit attacker) {
        if (!alive || dead) {
            return;
        }

        int rawDamage = Math.max(0, damage);
        if (rawDamage <= 0) {
            return;
        }

        // 统一“原始伤害 -> 护甲穿透 -> 防御减伤”链路：对齐 C++ `ApplyHurt` 的 defFactor 曲线。
        int penetration = (attacker != null) ? attacker.getArmorPenetration() : 0;
        int penetrationPercentPermille = (attacker != null) ? attacker.getArmorPenetrationPercentPermille() : 0;

        float afterDefense = AttributeCalculator.calculateDamageReductionCxx(
            rawDamage,
            physicalDefense,
            penetration,
            penetrationPercentPermille);

        // 兼容历史字段：全局伤害减免率（万分比）。
        // 注意：C++ ApplyHurt 里主要是“分类型 ReduceNum/ReducePercent”，全局字段仅作为 Java 侧保留扩展。
        int finalDamage = BattleMath.truncToInt(afterDefense);
        if (damageReduceRate > 0) {
            float r = Math.max(0f, 1.0f - (damageReduceRate / 10000.0f));
            finalDamage = BattleMath.truncToInt(finalDamage * r);
        }

        if (finalDamage < 0) {
            finalDamage = 0;
        }

        // 对齐 C++ ApplyHurt：即使不是通过 DamageEffect 进入，这里也应触发 Hurted/SkillHurt 等被动链。
        takeFinalDamageWithPassive(finalDamage, attacker, false, false, rawDamage, System.currentTimeMillis());

    }

    /**
     * 受到最终伤害（不再二次扣除防御）。
     *
     * 说明：战斗/技能系统里通常已经计算过减伤，这里只做最终扣血与事件派发。
     */
    public void takeFinalDamage(int damage, GameUnit attacker) {
        if (!alive || dead) {
            return;
        }
        if (damage <= 0) {
            return;
        }

        int actualDamage = damage;
        int beforeHp = currentHealth;
        long now = System.currentTimeMillis();
        lastDamageTakenTimeMillis = now;
        healthRecoverAccumulator = 0;
        lastHealthRecoverTime = now;

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        updateShieldState(now);
        int absorbed = 0;
        if (shieldValue > 0) {
            absorbed = Math.min(shieldValue, actualDamage);
            shieldValue -= absorbed;
            actualDamage -= absorbed;
            if (shieldValue <= 0) {
                shieldValue = 0;
                shieldExpireTimeMillis = 0;
            }
        }

        if (actualDamage <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", getObjectId(), damage,
                absorbed, shieldValue);
            return;
        }

        currentHealth -= actualDamage;
        totalDamageReceived += actualDamage;

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ `ChangeCurHP(..., SkillHurt, -value)` 的默认口径。
        lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillHurt;

        // 对齐 C++ `CSSNPC::ChangeCurHP`：NPC 在“被扣血但未死亡”时，会把 CurEnemyGUID 记为伤害来源。
        if (attacker != null && actualDamage > 0 && isNPC() && currentHealth > 0) {
            setCurrentEnemyObjGuid(attacker.getObjectId());
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", getObjectId(), actualDamage,
            currentHealth, absorbed);

        recordDamageTakenForRobotAi(actualDamage, attacker, now);
        notifyDamageTaken(actualDamage);

        boolean died = false;
        if (currentHealth <= 0) {
            die(attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", getObjectId(), attacker.getObjectId());
            }
        }

        recordKillIfNeeded(attacker, beforeHp, died);
    }

    public void takeFinalDamage(int damage) {
        takeFinalDamage(damage, null);
    }

    /**
     * 受到最终伤害，并补齐 C++ `ApplyHurt` 的被动触发链（Hurted/NormalAttackHurt/SkillHurt/Die/TargetDie）。
     * <p>
     * 注意：
     * - 这里的 rawHurtValue 语义为“减伤前/公式计算后的入参伤害”（对齐 C++ ApplyHurt 的 n32HurtValue）。
     * - 是否普攻由 normalAttack 控制，用于区分 NormalAttackHurt/SkillHurt。
     */
    public int takeFinalDamageWithPassive(int damage,
        GameUnit attacker,
        boolean normalAttack,
        boolean critical,
        int rawHurtValue,
        long currentTimeMillis) {

        if (!alive || dead) {
            return 0;
        }
        if (damage <= 0) {
            return 0;
        }

        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();

        int beforeHp = currentHealth;

        int remaining = damage;
        lastDamageTakenTimeMillis = now;
        healthRecoverAccumulator = 0;
        lastHealthRecoverTime = now;

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        updateShieldState(now);
        int absorbed = 0;
        if (shieldValue > 0) {
            absorbed = Math.min(shieldValue, remaining);
            shieldValue -= absorbed;
            remaining -= absorbed;
            if (shieldValue <= 0) {
                shieldValue = 0;
                shieldExpireTimeMillis = 0;
            }
        }

        if (remaining <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", getObjectId(), damage,
                absorbed, shieldValue);
            return 0;
        }

        int appliedDamage = remaining;

        currentHealth -= appliedDamage;

        boolean died = false;
        if (currentHealth <= 0) {
            die(attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", getObjectId(), attacker.getObjectId());
            }
        }

        int afterHp = Math.max(0, currentHealth);
        int actualDamage = Math.max(0, beforeHp - afterHp);

        if (actualDamage > 0) {
            totalDamageReceived += actualDamage;
        }

        // 对齐 C++ ApplyHurt：
        // - attacker.CurAtkGUID = victimGuid
        // - victim.CurEnemyGUID = attackerGuid
        // 仅在有效扣血时更新。
        if (attacker != null && actualDamage > 0) {
            attacker.setCurrentAttackerObjGuid(getObjectId());
            setCurrentEnemyObjGuid(attacker.getObjectId());
        }

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ApplyHurt
        // - 普攻 + 暴击 => BloastHurt
        // - 普攻非暴击 => NormalHurt
        // - 技能 => SkillHurt
        if (actualDamage > 0) {
            if (normalAttack) {
                lastHpChangeReason = critical
                    ? com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.BloastHurt
                    : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt;
            } else {
                lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillHurt;
            }
        }

        // 对齐 C++：暴击时额外广播 `NotifyBlastHurt`（用于客户端表现）。
        if (critical && actualDamage > 0) {
            BattleUnitContext s = getSession();
            if (s == null && attacker != null) {
                s = attacker.getSession();
            }
            if (s != null) {
                s.notifyBlastHurt(getObjectId(), actualDamage);
            }
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", getObjectId(), actualDamage,
            currentHealth, absorbed);

        if (actualDamage > 0) {
            recordDamageTakenForRobotAi(actualDamage, attacker, now);
            notifyDamageTaken(actualDamage);
        }

        // 对齐 C++ 被动触发链（ApplyHurt 的末尾触发）
        BattleUnitContext session = attacker != null ? attacker.getSession() : getSession();
        if (session == null) {
            session = getSession();
        }
        PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;

        if (pm != null && attacker != null) {
            int raw = rawHurtValue > 0 ? rawHurtValue : damage;
            raw = Math.max(0, raw);

            // 对齐 C++：致死链里的 Die / TargetDie 先于 Hurted / NormalAttackHurt / SkillHurt。
            if (died && beforeHp > 0) {
                pm.trigger(this, PassiveSkillTriggerType.DIE, attacker, 0, 0, 0, now);
                pm.trigger(attacker, PassiveSkillTriggerType.TARGET_DIE, this, 0, 0, 0, now);
            }

            if (actualDamage > 0) {
                // 受击者：Hurted
                pm.trigger(this, PassiveSkillTriggerType.HURTED, attacker, raw, 0, 0, now);

                // 攻击者：NormalAttackHurt / SkillHurt
                pm.trigger(attacker,
                    normalAttack ? PassiveSkillTriggerType.NORMAL_ATTACK_HURT : PassiveSkillTriggerType.SKILL_HURT,
                    this,
                    raw, 0, 0, now);
            }
        }

        recordKillIfNeeded(attacker, beforeHp, died);
        return actualDamage;

    }

    public int takeFinalDamageWithPassive(int damage, GameUnit attacker, boolean normalAttack, int rawHurtValue) {
        return takeFinalDamageWithPassive(damage, attacker, normalAttack, false, rawHurtValue,
            System.currentTimeMillis());
    }

    public int takeFinalDamageWithPassive(int damage,
        GameUnit attacker,
        boolean normalAttack,
        boolean critical,
        int rawHurtValue) {
        return takeFinalDamageWithPassive(damage, attacker, normalAttack, critical, rawHurtValue,
            System.currentTimeMillis());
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

    private void recordDamageTakenForRobotAi(int actualDamage, GameUnit attacker, long nowMillis) {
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

    public boolean hasShield() {
        updateShieldState(System.currentTimeMillis());
        return shieldValue > 0;
    }

    public void clearShield() {
        shieldValue = 0;
        shieldExpireTimeMillis = 0;
    }

    /**
     * 施加护盾（吸收伤害）。
     *
     * @param amount 护盾值（吸收点数）
     * @param currentTimeMillis 当前时间（ms）
     * @param durationMillis 持续时间（ms，<=0 表示“直到被打破”）
     * @param stackable 是否可叠加
     */
    public void applyShield(int amount, long currentTimeMillis, long durationMillis, boolean stackable) {
        if (!alive || dead) {
            return;
        }
        if (amount <= 0) {
            return;
        }

        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();
        long expireAt = (durationMillis > 0) ? (now + durationMillis) : Long.MAX_VALUE;

        updateShieldState(now);

        if (shieldValue <= 0) {
            shieldValue = amount;
            shieldExpireTimeMillis = expireAt;
            return;
        }

        if (stackable) {
            shieldValue += amount;
            shieldExpireTimeMillis = Math.max(shieldExpireTimeMillis, expireAt);
        } else {
            shieldValue = Math.max(shieldValue, amount);
            shieldExpireTimeMillis = Math.max(shieldExpireTimeMillis, expireAt);
        }
    }

    private void updateShieldState(long currentTimeMillis) {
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

    /**
     * 恢复生命值
     */
    public void restoreHealth(int amount) {
        restoreHealth(amount, com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt);
    }

    /**
     * 恢复生命值，并指定 reason（用于对齐 C++ ChangeCurHP 的表现语义，例如吸血用 SkillConsume）。
     */
    public void restoreHealth(int amount,
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason reason) {
        if (!alive || dead) {
            return;
        }

        if (amount <= 0) {
            return;
        }

        int oldHealth = currentHealth;
        currentHealth = Math.min(currentHealth + amount, maxHealth);
        int actualRestore = currentHealth - oldHealth;

        if (actualRestore > 0) {
            lastHpChangeReason = (reason != null)
                ? reason
                : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;
            LOGGER.debug("Unit {} restored {} HP, current HP {}", getObjectId(), actualRestore, currentHealth);
            notifyHealthRestored(actualRestore);
        }

    }

    /**
     * 扣除生命值，但不走受击/伤害被动链。
     *
     * <p>用于对齐 C++ `ChangeCurHP(..., SkillConsume, -value)` 这类资源消耗语义。
     */
    public boolean consumeHealth(int amount,
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason reason) {
        if (!alive || dead) {
            return false;
        }
        if (amount <= 0) {
            return true;
        }
        if (currentHealth < amount) {
            return false;
        }

        long now = System.currentTimeMillis();
        lastDamageTakenTimeMillis = now;
        healthRecoverAccumulator = 0;
        lastHealthRecoverTime = now;

        currentHealth -= amount;
        lastHpChangeReason = (reason != null)
            ? reason
            : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume;
        notifyDamageTaken(amount);
        if (currentHealth <= 0) {
            die();
        }
        return true;
    }

    /**
     * 恢复魔力值
     */
    public void restoreMana(int amount) {
        if (!alive || dead) {
            return;
        }

        if (amount == 0) {
            return;
        }

        int oldMana = currentMana;
        if (amount < 0) {
            long now = System.currentTimeMillis();
            lastManaConsumeTimeMillis = now;
            manaRecoverAccumulator = 0;
            lastManaRecoverTime = now;
        }

        int next = currentMana + amount;
        if (next < 0) {
            next = 0;
        } else if (next > maxMana) {
            next = maxMana;
        }
        currentMana = next;

        int delta = currentMana - oldMana;
        if (delta != 0) {
            lastMpChangeReason = (amount < 0)
                ? com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume
                : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;
            LOGGER.debug("Unit {} mana changed by {}, current mana {}", getObjectId(), delta, currentMana);
            notifyManaRestored(delta);
        }

    }

    /**
     * 死亡
     */
    public void die() {
        die(null);
    }

    /**
     * 死亡（对齐 C++ {@code CSSNPC::BeginAction_Dead(bool, CSSGameUnit* pcReasonGO)}）。
     *
     * @param killer 击杀者（C++ {@code pcReasonGO}），自耗/到期死亡传 null
     */
    public void die(GameUnit killer) {
        if (dead) {
            return;
        }

        LOGGER.info("Unit {} died", getObjectId());

        long now = System.currentTimeMillis();

        // 对齐 C++：死亡时打断移动（包含 FORCE 位移），并清理目标。
        stopMove(false);
        setTarget(null);

        this.alive = false;
        this.dead = true;
        this.deathTime = now;
        this.currentHealth = 0;
        this.deathCount++;

        // 对齐 C++ BeginAction_Dead：清空 CurAtk/CurEnemy
        this.currentAttackerObjGuid = 0;
        this.currentEnemyObjGuid = 0;

        // 对齐 C++：死亡态不应保留技能动作状态。
        clearSkillSyncState();

        // 死亡时清理护盾与控制状态（避免复活后残留）。
        clearShield();
        this.underControl = false;
        this.stunned = false;
        this.silenced = false;
        this.rooted = false;
        this.blinded = false;
        this.stunEndTime = 0;
        this.silenceEndTime = 0;
        this.rootEndTime = 0;
        this.blindEndTime = 0;
        lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt;
        notifyDead(killer);
    }

    /**
     * 复活
     */
    public void revive(int healthPercent) {
        if (!dead) {
            return;
        }
        LOGGER.info("Unit {} revived", getObjectId());
        // 复活：对齐 C++ AskRebornHero / Relive 收口：清理死亡态残留并恢复为可行动状态。
        stopMove(false);
        setTarget(null);
        clearShield();
        this.alive = true;
        this.dead = false;
        this.deathTime = 0;
        this.currentAttackerObjGuid = 0;
        this.currentEnemyObjGuid = 0;
        clearSkillSyncState();
        this.underControl = false;
        this.stunned = false;
        this.silenced = false;
        this.rooted = false;
        this.blinded = false;
        this.stunEndTime = 0;
        this.silenceEndTime = 0;
        this.rootEndTime = 0;
        this.blindEndTime = 0;
        this.currentHealth = Math.max(1, (int) (maxHealth * healthPercent / 100.0));

        this.currentMana = maxMana;

        // 对齐 C++ ResetPos：复活后若落点不可用（阻挡格/与站立单位重叠），则修正到最近可落点。
        BattleUnitContext session = getSession();
        if (session != null) {
            Position desired = getPosition();
            Position fixed = session.resetPos(desired, getObjectId(), true, true, 8);
            if (fixed != null) {
                setPosition(fixed);
            }
        }

        // 回生结束（若有）
        this.reliving = false;
        this.reliveEndTimeMillis = 0;

        lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;
        lastMpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;

        notifyRevived();
    }

    /**
     * 复活到指定的 HP/MP（用于对齐 C++ `SSPassitiveEffect_Relive`：base + percent*Max/1000）。
     */
    public void reviveTo(int targetHp, int targetMp) {
        if (!dead) {
            return;
        }

        LOGGER.info("Unit {} revived (specified value)", getObjectId());

        stopMove(false);
        setTarget(null);
        clearShield();

        this.alive = true;
        this.dead = false;
        this.deathTime = 0;

        this.currentAttackerObjGuid = 0;
        this.currentEnemyObjGuid = 0;

        clearSkillSyncState();

        this.underControl = false;

        this.stunned = false;
        this.silenced = false;
        this.rooted = false;
        this.blinded = false;
        this.stunEndTime = 0;
        this.silenceEndTime = 0;
        this.rootEndTime = 0;
        this.blindEndTime = 0;

        int hp = Math.max(1, Math.min(maxHealth, targetHp));

        int mp = Math.max(0, Math.min(maxMana, targetMp));

        this.currentHealth = hp;
        this.currentMana = mp;

        // 对齐 C++ ResetPos：复活后若落点不可用（阻挡格/与站立单位重叠），则修正到最近可落点。
        BattleUnitContext session = getSession();
        if (session != null) {
            Position desired = getPosition();
            Position fixed = session.resetPos(desired, getObjectId(), true, true, 8);
            if (fixed != null) {
                setPosition(fixed);
            }
        }

        // 回生结束（若有）
        this.reliving = false;
        this.reliveEndTimeMillis = 0;

        lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;
        lastMpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;

        notifyRevived();
    }

    public boolean isReliving() {
        return reliving;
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

    /**
     * 进入回生动作/中间态。
     */
    public void beginReliving(long reliveEndTimeMillis) {
        this.reliving = true;
        this.reliveEndTimeMillis = Math.max(0, reliveEndTimeMillis);
    }

    /**
     * 结束回生动作/中间态。
     */
    public void endReliving() {
        this.reliving = false;
        this.reliveEndTimeMillis = 0;
    }

    /**
     * 开始移动
     */
    public void startMove(Vector3 direction, double speed) {
        if (!alive || dead) {
            return;
        }
        if (direction == null) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveDir）。
        if (isUnderControl() || isStunned() || isRooted()) {
            return;
        }

        // DIR 移动会覆盖目标点移动意图，清理路径。

        this.movePath = null;
        this.movePathIndex = 0;

        this.moving = true;
        this.moveMode = MoveMode.DIR;
        this.hasMoveTarget = false;
        this.forceMoveEndTimeMillis = 0;
        this.forceMoveSpeed = 0;

        this.moveSpeed = Math.min(speed, this.speed);
        direction.normalize();
        Vector3 normalized = new Vector3(direction.x, direction.y, direction.z);
        this.setDirection(normalized);

        LOGGER.debug("Unit {} started moving (DIR), dir: {}, speed: {}", getObjectId(), normalized, moveSpeed);

        // 对齐 C++ AskStartMoveDir：起步时立刻做一次 now+100ms 预检（避免刚起步就卡住）。
        BattleUnitContext session = getSession();
        boolean checkStatic = navMap != null;
        boolean checkDynamic = session != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(getDirection(), moveSpeed, session, checkStatic, checkDynamic)) {
                if (!tryTurnDirForBlocked(moveSpeed, session, checkStatic, checkDynamic)) {
                    stopMove();
                }
            }
        }

        notifyMoved();

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (moving) {
            PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(this, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    /**
     * MoveTar：移动到目标点（服务端推进，不再直接 setPos 传送）。
     */
    public void moveToPosition(double targetX, double targetZ, double speed) {
        if (!alive || dead) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveTar）。
        if (isUnderControl() || isStunned() || isRooted()) {
            return;
        }

        // 默认 MoveTar：直线追目标（无寻路），清理历史路径。

        this.movePath = null;
        this.movePathIndex = 0;

        this.moving = true;
        this.moveMode = MoveMode.TARGET;
        this.hasMoveTarget = true;
        this.moveTargetX = targetX;
        this.moveTargetZ = targetZ;
        this.forceMoveEndTimeMillis = 0;
        this.forceMoveSpeed = 0;

        this.moveSpeed = Math.min(speed, this.speed);

        LOGGER.debug("Unit {} started moving (TARGET), target=({},{}), speed={}", getObjectId(), targetX, targetZ,
            moveSpeed);

        // 对齐 C++ AskStartMoveToTar：起步时立刻做一次 now+100ms 预检。
        BattleUnitContext session = getSession();
        boolean checkStatic = navMap != null;
        boolean checkDynamic = session != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(getDirection(), moveSpeed, session, checkStatic, checkDynamic)) {
                // Tar：优先重寻路（防止直线追目标一开步就撞单位/墙）。
                boolean repathOk = repathToMoveTarget(session, System.currentTimeMillis());
                if (!repathOk) {
                    stopMove();
                }
            }
        }

        notifyMoved();

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (moving) {
            PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(this, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    /**
     * MoveTar（带寻路路径）：按 waypoint 逐段推进。
     * <p>
     * 注意：path 不要求包含起点；一般传入“拐点/终点”的世界坐标列表。
     */
    public void moveToPositionWithPath(java.util.List<WorldPoint> path,

        double targetX,
        double targetZ,
        double speed) {
        if (!alive || dead) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveTar）。
        if (isUnderControl() || isStunned() || isRooted()) {
            return;
        }

        this.movePath = (path != null && !path.isEmpty()) ? path : null;

        this.movePathIndex = 0;

        this.moving = true;
        this.moveMode = MoveMode.TARGET;
        this.hasMoveTarget = true;
        this.moveTargetX = targetX;
        this.moveTargetZ = targetZ;
        this.forceMoveEndTimeMillis = 0;
        this.forceMoveSpeed = 0;

        this.moveSpeed = Math.min(speed, this.speed);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Unit {} started moving (TARGET+PATH), target=({},{}), speed={}, pathPoints={}",
                getObjectId(), targetX, targetZ, moveSpeed, this.movePath != null ? this.movePath.size() : 0);
        }

        // 起步时做一次 now+100ms 预检：若路径第一段就会撞到墙/单位，则尝试重寻路。
        BattleUnitContext session = getSession();
        boolean checkStatic = navMap != null;
        boolean checkDynamic = session != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(getDirection(), moveSpeed, session, checkStatic, checkDynamic)) {
                boolean repathOk = repathToMoveTarget(session, System.currentTimeMillis());
                if (!repathOk) {
                    stopMove();
                }
            }
        }

        notifyMoved();

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (moving) {
            PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(this, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    /**
     * ForceMove：强制位移（技能击退/冲刺等）。
     *
     * 说明：当前阶段只做服务端位置推进；下行 ForceMove 表现协议在后续效果类型里补齐。
     */
    public void startForceMove(Vector3 direction, double speed, long durationMillis) {
        startForceMove(0, direction, speed, durationMillis, true, null);
    }

    /**
     * @param ifImpact 是否检测碰撞（对齐 C++ `AskStartMoveForced(pObj, dir, speed, ifImpact)`）。
     */
    public void startForceMove(Vector3 direction, double speed, long durationMillis, boolean ifImpact) {
        startForceMove(0, direction, speed, durationMillis, ifImpact, null);
    }

    /**
     * ForceMove（带 effectId/MoveHolder）：用于补齐下行协议 + Controlled/MoveHolder 边界。
     */
    public void startForceMove(int effectId,
        Vector3 direction,
        double speed,
        long durationMillis,
        boolean ifImpact,
        MoveHolder holder) {
        // 兼容旧调用点：忽略返回值。
        tryStartForceMove(effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    /**
     * 尝试开始 ForceMove。
     * <p>
     * 对齐 C++ `CSSSkillEffect_Move::StartMove`：只有在确实启动成功后，外层才应发送 StartForceMove 协议。
     *
     * @return true=成功进入 FORCE；false=未能启动（例如起步就会撞墙/撞人）
     */
    public boolean tryStartForceMove(int effectId,
        Vector3 direction,
        double speed,
        long durationMillis,
        boolean ifImpact,
        MoveHolder holder) {
        if (!alive || dead) {
            return false;
        }
        if (direction == null) {
            return false;
        }
        if (durationMillis <= 0) {
            return false;
        }

        // FORCE 打断目标点移动，清理路径。
        this.movePath = null;
        this.movePathIndex = 0;

        this.moving = true;
        this.moveMode = MoveMode.FORCE;
        this.hasMoveTarget = false;

        // 对齐 C++ BeginAction_Controled：强制位移期间不可施法。
        this.underControl = true;
        this.forceMoveAppliedControl = true;

        this.moveHolder = holder;
        this.forceMoveEffectId = effectId;

        Vector3 dir = new Vector3(direction.x, direction.y, direction.z);
        dir.normalize();
        this.forceMoveDirection = dir;
        this.forceMoveSpeed = Math.max(0, speed);
        this.forceMoveEndTimeMillis = System.currentTimeMillis() + durationMillis;
        this.forceMoveImpact = ifImpact;

        this.setDirection(dir);

        // 立即做一次 100ms 预测预检（对齐 C++ AskStartMoveForced 前的可移动性判定）。
        if (ifImpact && navMap != null) {
            BattleUnitContext session = getSession();
            if (predictStepBlocked(dir, forceMoveSpeed, session, true, true)) {

                // 起步即遇阻：视为未启动成功（不发送 Start，也不发送 Stop）。
                stopMove(false);
                return false;
            }
        }

        notifyMoved();

        LOGGER.debug(
            "Unit {} started forced displacement (FORCE), effectId={}, dir={}, speed={}, durationMs={}, ifImpact={}",
            getObjectId(), effectId, dir, forceMoveSpeed, durationMillis, ifImpact);
        return true;
    }

    /**
     * 停止移动。
     * <p>
     * 注意：FORCE 位移（技能强制位移）默认视为“被打断”，不发送 `StartForceMoveStop` 协议；
     * 只有 MoveEffect 在“正常结束”时才应调用 {@link #stopMove(boolean)} 并传入 true。
     */
    public void stopMove() {
        boolean finished = this.moveMode != MoveMode.FORCE;
        stopMove(finished);
    }

    /**
     * 停止移动，并指明是否“正常结束”（对齐 C++ MoveEffect 的 StopMove 分支）。
     *
     * @param finished true=正常结束（会发 Stop 协议并允许触发后续效果链）；false=被打断/遇阻停止
     */
    public void stopMove(boolean finished) {
        boolean wasMoving = this.moving;
        MoveMode prevMode = this.moveMode;
        int effectId = this.forceMoveEffectId;
        MoveHolder holder = this.moveHolder;

        this.moving = false;
        this.moveMode = MoveMode.NONE;
        this.hasMoveTarget = false;
        boolean prevForceImpact = this.forceMoveImpact;

        this.forceMoveEndTimeMillis = 0;
        this.forceMoveSpeed = 0;
        this.forceMoveImpact = true;
        this.movePath = null;
        this.movePathIndex = 0;

        // 对齐 C++：FORCE 位移结束（包含遇阻/被打断）时，最终落点需要做 ResetPos（避免落在阻挡格/与站立单位重叠导致穿模）。
        if (prevMode == MoveMode.FORCE) {
            BattleUnitContext session = getSession();
            if (session != null) {

                com.gzc.just.play.last.war.sceneserver.gameobject.base.Position desired =
                    new com.gzc.just.play.last.war.sceneserver.gameobject.base.Position(getPosX(), getPosY(),
                        getPosZ());

                // ifImpact=false：允许穿过动态阻挡，但仍需避免落在静态阻挡（墙/不可走格）。
                boolean checkDynamic = prevForceImpact;
                com.gzc.just.play.last.war.sceneserver.gameobject.base.Position fixed =
                    session.resetPos(desired, getObjectId(), true, checkDynamic, 8);
                if (fixed != null) {
                    setPosX(fixed.getX());
                    setPosY(fixed.getY());
                    setPosZ(fixed.getZ());
                }
            }
        }

        // 对齐 C++ EndAction_Controled：FORCE 位移结束后回收 Controlled 状态
        if (prevMode == MoveMode.FORCE && forceMoveAppliedControl) {
            this.underControl = false;
            this.forceMoveAppliedControl = false;
        }

        // 对齐 C++ NotifyStopMoveToGC：StopForceMove 只在“正常结束”时下发。
        if (wasMoving && prevMode == MoveMode.FORCE && effectId > 0 && finished) {
            BattleUnitContext session = getSession();
            if (session != null) {

                session.notifySkillModelStartForceMoveStop(getObjectId(), effectId,
                    new com.gzc.just.play.last.war.sceneserver.gameobject.base.Position(getPosX(), getPosY(),
                        getPosZ()));
            }
        }

        // MoveHolder 回调
        if (wasMoving && prevMode == MoveMode.FORCE && holder != null) {
            try {
                holder.onForceMoveStopped(this, effectId, finished);
            } catch (Exception e) {
                LOGGER.warn("MoveHolder onForceMoveStopped failed: unit={} effectId={} finished={}", getObjectId(),
                    effectId, finished, e);
            }
        }

        this.forceMoveEffectId = 0;
        this.moveHolder = null;

        LOGGER.debug("Unit {} stopped moving (prevMode={}, finished={})", getObjectId(), prevMode, finished);
    }

    /**
     * 瞬移到指定位置：
     * - 立即停止所有移动模式（TARGET/DIR/FORCE）
     * - 更新位置
     * - 触发移动通知（用于下行同步/视野广播）
     */
    public void teleportTo(Position dst) {
        if (dst == null) {
            return;
        }

        // 对齐 C++：Teleport/安放落点统一走 ResetPos，避免落在阻挡格/与站立单位重叠导致穿模。
        Position finalPos = dst;
        BattleUnitContext session = getSession();
        if (session != null) {
            finalPos = session.resetPos(dst, getObjectId(), true, true, 8);
        }

        this.setPosition(finalPos);
        // Teleport 会打断已有移动（尤其是技能 FORCE 位移），对齐 C++：不应视为“正常结束”。
        this.stopMove(false);
        notifyMoved();
    }

    public void setNavMap(GridNavMap navMap) {
        this.navMap = navMap;
    }

    public GridNavMap getNavMap() {
        return navMap;
    }

    public boolean canAttemptPathFind(long nowMillis) {
        return (nowMillis - lastPathFailStartTimeMillis) >= PATHFIND_FAIL_THROTTLE_MS;
    }

    public void markPathFindFailed(long nowMillis) {
        this.lastPathFailStartTimeMillis = nowMillis;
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

    private void recordKillIfNeeded(GameUnit attacker, int beforeHp, boolean died) {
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
            restoreHealth(recoverAmount);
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
            restoreMana(recoverAmount);
            manaRecoverAccumulator -= recoverAmount;
            lastManaRecoverTime = currentTime;
        }
    }

    /**
     * 更新移动
     */
    private void updateMove(long currentTime, long deltaTime) {
        if (!moving) {
            return;
        }

        // 本 tick 到当前目标点（waypoint 或终点）的剩余距离；<0 表示当前不是 TARGET 模式。
        double targetRemainDistance = -1.0;

        // 对齐 C++：单次步进最大 clamp 到 500ms，避免网络抖动/线程卡顿导致大跨步穿墙。
        if (deltaTime < 0) {
            deltaTime = 0;
        } else if (deltaTime > 500) {
            deltaTime = 500;
        }

        if (moveMode == MoveMode.FORCE) {
            if (forceMoveEndTimeMillis > 0 && currentTime >= forceMoveEndTimeMillis) {
                // 对齐 C++：FORCE 位移时间到属于“正常结束”，允许下发 StopForceMove 协议。
                stopMove(true);
                notifyMoved();
                return;
            }

            // FORCE：按强制方向推进
            if (forceMoveDirection != null) {
                this.setDirection(forceMoveDirection);
            }
        } else if (moveMode == MoveMode.TARGET && hasMoveTarget) {
            // 目标点移动：如果存在 A* 计算出的路径点，则优先走当前 waypoint；否则直线追终点。
            double tx = moveTargetX;
            double tz = moveTargetZ;

            if (movePath != null && movePathIndex < movePath.size()) {
                while (movePathIndex < movePath.size()) {
                    var wp = movePath.get(movePathIndex);
                    double wdx = wp.x() - getPosX();
                    double wdz = wp.z() - getPosZ();
                    double wd2 = wdx * wdx + wdz * wdz;
                    if (wd2 <= PATH_WAYPOINT_REACH_DIST2) {
                        movePathIndex++;
                        continue;
                    }
                    tx = wp.x();
                    tz = wp.z();
                    break;
                }

                if (movePathIndex >= movePath.size()) {
                    // waypoint 全部走完，切回直线追终点。
                    movePath = null;
                    movePathIndex = 0;
                    tx = moveTargetX;
                    tz = moveTargetZ;
                }
            }

            double dx = tx - getPosX();
            double dz = tz - getPosZ();
            double d2 = dx * dx + dz * dz;

            // 只有在“终点直追模式”才判断到达终点。
            if (movePath == null && d2 <= 0.04) { // 0.2m 以内视为到达
                stopMove();
                notifyMoved();
                return;
            }

            if (d2 > 1e-12) {
                double d = Math.sqrt(d2);
                // 记录到当前目标点的剩余距离：后面用于把本 tick 的步长截断在目标点上（见下方 clamp）。
                targetRemainDistance = d;
                Vector3 dir = new Vector3((float) (dx / d), 0f, (float) (dz / d));
                this.setDirection(dir);
            }
        }

        Vector3 dir = getDirection();
        if (dir == null) {
            return;
        }
        if (dir.x == 0.0 && dir.y == 0.0 && dir.z == 0.0) {
            return;
        }

        double spd;
        if (moveMode == MoveMode.FORCE) {
            spd = forceMoveSpeed;
        } else {
            spd = moveSpeed;
        }
        if (spd <= 0) {
            return;
        }

        // 100ms 预测步进预检：避免网络抖动/大步长导致穿墙/穿模（对齐 C++ SSMoveMgr 的 TestNextStepMove 思路）。
        BattleUnitContext session = getSession();
        boolean allowImpact = (moveMode != MoveMode.FORCE) || forceMoveImpact;

        boolean checkStatic = allowImpact && navMap != null;
        boolean checkDynamic = allowImpact && session != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(dir, spd, session, checkStatic, checkDynamic)) {
                if (moveMode == MoveMode.DIR) {
                    if (!tryTurnDirForBlocked(spd, session, checkStatic, checkDynamic)) {
                        stopMove();
                        notifyMoved();
                        return;
                    }
                    // 方向可能已被转向，刷新一下。
                    dir = getDirection();
                } else if (moveMode == MoveMode.TARGET && hasMoveTarget) {
                    // Tar：遇阻优先重寻路（而不是直接 stop）。
                    if (repathToMoveTarget(session, currentTime)) {
                        // 本 tick 不再继续推进，让下一个 tick 重新计算 waypoint 与方向。
                        return;
                    }
                    stopMove();
                    notifyMoved();
                    return;
                } else {
                    // FORCE：若做碰撞检测则遇阻直接停止。
                    stopMove();
                    notifyMoved();
                    return;
                }
            }
        }

        double moveDistance = spd * deltaTime / 1000.0;

        // 对齐 C++ CSSMoveMgr::CheckTargetMoveStatus（SSMoveMgr.cpp:502-534）：
        // C++ 用「到目标点的方向向量发生符号翻转」判定已经越过目标点，然后推进到下一目标/停止。
        // Java 原先直接推进整步，一旦步长大于剩余距离就会越过目标点，下一 tick 方向翻转再整步退回去，
        // 单位在两个点之间无限过冲震荡，永远到不了「0.2m 内视为到达」的判定——表现为小兵原地踏步。
        // 这里把最后一步截断到目标点上，等价于 C++ 的越过即抵达。
        if (targetRemainDistance >= 0.0 && moveDistance > targetRemainDistance) {
            moveDistance = targetRemainDistance;
        }

        if (moveDistance <= 0) {
            return;
        }

        // 保存本次推进的起点，用于做“移动轨迹静态碰撞修正”。
        double startX = getPosX();
        double startY = getPosY();
        double startZ = getPosZ();

        Vector3 movement = dir.scale((float) moveDistance);

        double rawX = startX + movement.getX();
        double rawY = startY + movement.getY();
        double rawZ = startZ + movement.getZ();

        double newX = Math.max(mapMinX(), Math.min(mapMaxX(), rawX));
        double newZ = Math.max(mapMinZ(), Math.min(mapMaxZ(), rawZ));

        // 如果被边界截断，直接停下（基础阻挡）
        if (Math.abs(newX - rawX) > 1e-6 || Math.abs(newZ - rawZ) > 1e-6) {
            setPosX(newX);
            setPosY(rawY);
            setPosZ(newZ);
            stopMove();
            notifyMoved();
            return;
        }

        // 静态阻挡：如果移动轨迹穿过不可走格，回退到“最后可落点”。
        if (allowImpact && navMap != null) {
            double[] adjusted = (session != null)
                ? session.resetPosByPath(getObjectId(), startX, startZ, newX, newZ, true, false)
                : adjustMoveByStaticCollision(startX, startZ, newX, newZ);
            double ax = adjusted[0];
            double az = adjusted[1];

            if (Math.abs(ax - newX) > 1e-6 || Math.abs(az - newZ) > 1e-6) {
                setPosX(ax);
                setPosY(rawY);
                setPosZ(az);

                boolean repathOk = false;
                if (moveMode == MoveMode.TARGET && hasMoveTarget) {
                    repathOk = repathToMoveTarget(session, currentTime);
                }
                if (!repathOk) {
                    stopMove();
                }
                notifyMoved();
                return;
            }
        }

        // 动态阻挡：站立单位作为圆形阻挡，避免穿模/互卡（对齐 C++ FindDynamicBlock + Move 阶段碰撞）。
        if (allowImpact && session != null) {
            double[] adjusted = session.resetPosByPath(getObjectId(), startX, startZ, newX, newZ, false, true);
            double ax = adjusted[0];
            double az = adjusted[1];

            if (Math.abs(ax - newX) > 1e-6 || Math.abs(az - newZ) > 1e-6) {
                setPosX(ax);
                setPosY(rawY);
                setPosZ(az);

                boolean repathOk = false;
                if (moveMode == MoveMode.TARGET && hasMoveTarget) {
                    repathOk = repathToMoveTarget(session, currentTime);
                }
                if (!repathOk) {
                    stopMove();
                }
                notifyMoved();
                return;
            }
        }

        setPosX(newX);
        setPosY(rawY);
        setPosZ(newZ);

        notifyMoved();
    }

    /**
     * 预测 100ms 后的位置是否会进入阻挡（静态 + 动态）。
     * <p>
     * 对齐 C++ `TestNextStepMove` 的“保护性阈值”思路：先做 100ms 预检，避免刚起步/卡顿大步长导致穿模。
     */
    private boolean predictStepBlocked(Vector3 dir,
        double speed,
        BattleUnitContext session,
        boolean checkStatic,
        boolean checkDynamic) {
        if (dir == null) {
            return false;
        }
        // 对齐 C++：固定用 100ms 做预测预检。
        double predictDistance = speed * 0.1;
        double px = getPosX() + dir.getX() * predictDistance;
        double pz = getPosZ() + dir.getZ() * predictDistance;

        if (checkStatic && navMap != null && isStaticBlockedAt(px, pz)) {
            return true;
        }
        if (checkDynamic && session != null && isDynamicBlockedAt(px, pz, session)) {
            return true;
        }
        return false;
    }

    /**
     * 对齐 C++ `TryTurnDir`：在 DIR 移动遇到阻挡时，尝试把方向对齐到 45 度栅格并做少量候选转向。
     */
    private boolean tryTurnDirForBlocked(double speed, BattleUnitContext session, boolean checkStatic,
        boolean checkDynamic) {
        Vector3 cur = getDirection();
        if (cur == null) {
            return false;
        }

        double angle = Math.atan2(cur.getZ(), cur.getX());
        if (angle < 0) {
            angle += Math.PI * 2;
        }
        // floor(angle / (pi/4))
        int angleIndex = (int) Math.floor(angle / Math.PI * 4.0);
        double base = angleIndex * (Math.PI / 4.0);

        double[] candidates =
            new double[]{base, base + (Math.PI / 4.0), base - (Math.PI / 4.0), base + (Math.PI / 2.0)};
        for (double a : candidates) {
            double nx = Math.cos(a);
            double nz = Math.sin(a);
            Vector3 ndir = new Vector3((float) nx, 0f, (float) nz);
            // 复用预测规则：100ms 后不撞墙/不撞动态阻挡即可认为可用。
            if (!predictStepBlocked(ndir, speed, session, checkStatic, checkDynamic)) {
                this.setDirection(ndir);
                return true;
            }
        }
        return false;
    }

    /**
     * 对齐 C++ ResetPos/GetLastFreePosByPath 的最小实现：
     * 给定一段“起点 -> 终点”的移动轨迹，若中途撞到静态阻挡，则回退到最后一个可落点。
     */
    private double[] adjustMoveByStaticCollision(double startX, double startZ, double endX, double endZ) {
        if (navMap == null) {
            return new double[]{endX, endZ};
        }
        if (isStaticBlockedAt(startX, startZ)) {
            return new double[]{startX, startZ};
        }

        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[]{endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        double cell = Math.max(1e-6, navMap.getCellSize());
        double step = Math.max(0.1, cell * 0.5);
        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isStaticBlockedAt(x, z)) {
                // 二分逼近最后一个可落点（lastFree 是 free，(x,z) 是 blocked）
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isStaticBlockedAt(mx, mz)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[]{fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[]{endX, endZ};
    }

    /**
     * 动态阻挡判定：把“站立单位”当作圆形阻挡（对齐 C++ FindDynamicBlock）。
     * <p>
     * 说明：这里只做最小闭环的“点 vs 圆”判定；移动阶段再叠加 segment 采样逼近，近似防穿模。
     */
    private boolean isDynamicBlockedAt(double worldX, double worldZ, BattleUnitContext session) {
        if (session == null) {
            return false;
        }
        if (getImpactType() == ImpactType.NO_IMPACT) {
            return false;
        }

        var units = session.getUnitRegistry().getUnitsMap();
        if (units == null || units.isEmpty()) {
            return false;
        }

        double moverRadius = getCollisionRadius();
        if (moverRadius <= 0) {
            moverRadius = DEFAULT_UNIT_RADIUS;
        }

        for (GameUnit u : units.values()) {
            if (u == null) {
                continue;
            }
            long id = u.getObjectId();
            if (id <= 0 || id == this.getObjectId()) {
                continue;
            }
            if (!u.ifCanImpact()) {
                continue;
            }
            // 对齐 C++：只把 Stand 的对象当阻挡，moving 的不当阻挡避免互卡。
            if (u.isMoving()) {
                continue;
            }
            // 对齐 C++：Group/All/NoImpact 碰撞规则
            if (!canCollideWith(u)) {
                continue;
            }

            double dx = u.getPosX() - worldX;
            double dz = u.getPosZ() - worldZ;
            if (Math.abs(dx) > DYNAMIC_BLOCK_NEAR_RANGE || Math.abs(dz) > DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double rr = moverRadius + Math.max(0.0, u.getCollisionRadius());
            if (rr <= 0) {
                rr = moverRadius + DEFAULT_UNIT_RADIUS;
            }
            double rr2 = rr * rr;

            if ((dx * dx + dz * dz) <= rr2) {
                return true;
            }
        }
        return false;

    }

    /**
     * Tar 模式遇阻时的重寻路（对齐 C++ `ReFindPath` 的最小闭环）。
     */
    private boolean repathToMoveTarget(BattleUnitContext session, long nowMillis) {
        if (session == null || !hasMoveTarget) {
            return false;
        }
        if (navMap == null) {
            return false;
        }
        if (nowMillis - lastRepathAttemptTimeMillis < REPATH_THROTTLE_MS) {
            return false;
        }
        lastRepathAttemptTimeMillis = nowMillis;

        GridNavMap map = navMap;

        int sx = map.toCellX(getPosX());
        int sy = map.toCellY(getPosZ());
        int tx = map.toCellX(moveTargetX);
        int ty = map.toCellY(moveTargetZ);

        // 动态阻挡：站立单位 -> 圆形障碍（半径叠加）。
        // 注意：这里必须与 BattleUnitContext.isDynamicBlockedAt 的碰撞规则一致（Group/All/NoImpact），否则寻路与移动阶段会分叉。
        ArrayList<AStarPathFinder.CircleObstacle> obstacles = new ArrayList<>();
        var units = session.getUnitRegistry().getUnitsMap();
        if (units != null && !units.isEmpty() && getImpactType() != ImpactType.NO_IMPACT) {
            double moverRadius = getCollisionRadius();
            if (moverRadius <= 0) {
                moverRadius = DEFAULT_UNIT_RADIUS;
            }

            for (GameUnit u : units.values()) {
                if (u == null) {
                    continue;
                }
                long id = u.getObjectId();
                if (id <= 0 || id == this.getObjectId()) {
                    continue;
                }
                if (!u.ifCanImpact() || u.isMoving()) {
                    continue;
                }
                if (!canCollideWith(u)) {
                    continue;
                }

                double dx = u.getPosX() - getPosX();
                double dz = u.getPosZ() - getPosZ();
                if (Math.abs(dx) > DYNAMIC_BLOCK_NEAR_RANGE || Math.abs(dz) > DYNAMIC_BLOCK_NEAR_RANGE) {
                    continue;
                }

                double r = moverRadius + Math.max(0.0, u.getCollisionRadius());
                if (r <= 0) {
                    r = DEFAULT_UNIT_RADIUS + DEFAULT_UNIT_RADIUS;
                }
                obstacles.add(new AStarPathFinder.CircleObstacle(u.getPosX(), u.getPosZ(), r));

            }
        }

        AStarPathFinder.DynamicBlockProvider dynamic = new AStarPathFinder.CircleDynamicBlockProvider(map, obstacles);

        // 若终点格不可走，尝试找附近可落点（对齐 C++ ResetPos/找邻近可落点的思路）。
        int[] fixedTarget = findNearestFreeCell(map, dynamic, tx, ty, 3);
        if (fixedTarget == null) {
            return false;
        }
        tx = fixedTarget[0];
        ty = fixedTarget[1];

        AStarPathResult result = A_STAR.findPath(map, sx, sy, tx, ty, true, dynamic, A_STAR_OPTIONS);
        if (!result.isSuccess()) {
            return false;
        }
        List<AStarPathResult.Cell> cells = result.getPath();
        if (cells == null || cells.size() <= 1) {
            return false;
        }

        ArrayList<WorldPoint> wps = new ArrayList<>(Math.max(0, cells.size() - 1));
        for (int i = 1; i < cells.size(); i++) {
            AStarPathResult.Cell c = cells.get(i);
            wps.add(new WorldPoint(map.cellCenterX(c.x()), map.cellCenterZ(c.y())));
        }

        this.movePath = wps.isEmpty() ? null : wps;
        this.movePathIndex = 0;
        return this.movePath != null;
    }

    private int[] findNearestFreeCell(GridNavMap map,
        AStarPathFinder.DynamicBlockProvider dynamic,
        int tx,
        int ty,
        int maxRadius) {
        if (map == null || dynamic == null) {
            return null;
        }
        if (maxRadius < 0) {
            maxRadius = 0;
        }
        if (map.isInside(tx, ty) && !map.isStaticBlocked(tx, ty) && !dynamic.isBlocked(tx, ty)) {
            return new int[]{tx, ty};
        }

        for (int r = 1; r <= maxRadius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue;
                    }
                    int cx = tx + dx;
                    int cy = ty + dy;
                    if (!map.isInside(cx, cy)) {
                        continue;
                    }
                    if (map.isStaticBlocked(cx, cy) || dynamic.isBlocked(cx, cy)) {
                        continue;
                    }
                    return new int[]{cx, cy};
                }
            }
        }
        return null;
    }

    private boolean isStaticBlockedAt(double worldX, double worldZ) {
        if (navMap == null) {
            return false;
        }
        return navMap.isStaticBlockedAt(worldX, worldZ);
    }

    /**
     * 检查死亡状态
     */
    protected abstract void checkDeadState();

    // 通知方法

    private void notifyDamageTaken(int damage) {
        listeners.forEach(listener -> listener.onDamageTaken(this, damage));
    }

    private void notifyHealthRestored(int amount) {
        listeners.forEach(listener -> listener.onHealthRestored(this, amount));
    }

    private void notifyManaRestored(int amount) {
        listeners.forEach(listener -> listener.onManaRestored(this, amount));
    }

    private void notifyDead(GameUnit killer) {
        listeners.forEach(listener -> listener.onDead(this, killer));
    }

    private void notifyRevived() {
        listeners.forEach(listener -> listener.onRevived(this));
    }

    private void notifyMoved() {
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
                return speed;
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
                this.speed += delta;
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
     * 治疗
     */
    public void heal(int amount) {
        if (amount <= 0 || isDead()) {
            return;
        }

        int oldHealth = currentHealth;
        currentHealth = Math.min(maxHealth, currentHealth + amount);
        int actualHeal = currentHealth - oldHealth;

        if (actualHeal > 0) {
            lastHpChangeReason = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;
            notifyHealthRestored(actualHeal);
        }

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
        this.moveSpeed += value;
    }

    public void multiplyMoveSpeed(float multiplier) {
        this.moveSpeed *= multiplier;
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
        if (moving && moveMode != MoveMode.FORCE) {
            if (underControl || stunned || rooted) {
                stopMove(false);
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

package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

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
@Getter
@Setter
public abstract class GameUnit extends GameObject implements InBattlePojo {

    /** 所属战斗：对齐 C++ CSSGameObject::m_pcBattle，构造时注入，生命周期内不变。 */
    private final BattleCapabilityBundle battleSession;

    /** 按能力域拆分的 BattleCombatAccess 句柄。 */
    private final BattleCombatAccess combatAccess;
    /** 按能力域拆分的 BattleMovementAccess 句柄。 */
    private final BattleMovementAccess movementAccess;
    /** 按能力域拆分的 BattleUnitBehaviorAccess 句柄。 */
    private final BattleUnitBehaviorAccess behaviorAccess;
    /** 按能力域拆分的 BattleUnitLookup 句柄。 */
    private final BattleUnitLookup unitLookup;
    /** 按能力域拆分的 BattleUnitSpaceLookup 句柄。 */
    private final BattleUnitSpaceLookup unitSpace;
    /** 按能力域拆分的 BattleMessageGateway 句柄。 */
    private final BattleMessageGateway messageGateway;
    /** 按能力域拆分的 BattlePlayerIntentLookup 句柄。 */
    private final BattlePlayerIntentLookup playerIntent;
    /** 按能力域拆分的 BattleIdentityAccess 句柄。 */
    private final BattleIdentityAccess identity;
    /** 按能力域拆分的 BattleConfigLookup 句柄。 */
    private final BattleConfigLookup configLookup;
    /** 按能力域拆分的 BattleRobotSkillMemoryAccess 句柄。 */
    private final BattleRobotSkillMemoryAccess robotSkillMemory;
    /** 按能力域拆分的 BattleEffectChainAccess 句柄。 */
    private final BattleEffectChainAccess effectChain;
    /** 按能力域拆分的 BattleLifecycleAccess 句柄。 */
    private final BattleLifecycleAccess lifecycle;
    /** 按能力域拆分的 BattleNotifyGateway 句柄。 */
    private final BattleNotifyGateway notifyGateway;
    /** 按能力域拆分的 BattleOutboundGateway 句柄。 */
    private final BattleOutboundGateway outbound;

    /** 锁定目标 objguid：对齐 C++ CSSGameUnit::GetLockedTargetGUID / ClearLockedTargetGUID，0 表示未锁定。 */
    private long lockedTargetObjGuid;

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
     * 对齐 C++ `SetObjTotalLife`：当寿命到期时应自动消失（BattleCapabilityBundle 统一回收）。
     * 0 表示不限制寿命。
     */
    private int summonTotalLifeTimeMs = 0;

    /** 召唤物到期时间戳（ms；0 表示未设置/不限制）。 */
    private long summonExpireAtMillis = 0;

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

    // 战斗相关

    private GameUnit currentTarget;     // 当前目标

    /**
     * 通用 NPC AI（对齐 C++ `SSAI`/`AiBehaviorAccess` 的最小闭环）。
     * <p>
     * 说明：
     * - 仅当外部显式注入时启用（默认 null）。
     * - 由 {@link #onHeartBeat(long, long)} 在 battle tick 内驱动（对齐 C++ CSSGameUnit::OnHeartBeat()）。
     */
    private AiBehaviorAccess aiController;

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
    private GSToGC.HPMPChangeReason lastHpChangeReason =
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt;

    /** MP 最近一次变化原因（用于广播 reason）。 */
    private GSToGC.HPMPChangeReason lastMpChangeReason =
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.RecoverHurt;

    // ==================== 技能态 SyncState（Prepare/Releasing/Using/Lasting） ====================

    /** 当前技能态（用于对齐 C++ `SyncState` 的四类技能动作状态消息）。 */
    private com.gzc.just.play.last.war.sceneserver.skill.SkillState skillSyncState =
        com.gzc.just.play.last.war.sceneserver.skill.SkillState.FREE;

    /** 当前技能态对应 skillId。 */
    private int skillSyncSkillId = 0;

    /** 当前技能态对应 targuid（无目标时为 0）。 */
    private long skillSyncTargetGuid = 0;

    private int totalDamageDealt;       // 总伤害输出

    private int totalDamageReceived;    // 总伤害承受

    private int killCount;              // 击杀数

    private int deathCount;             // 死亡次数

    // 监听器
    private List<GameUnitListener> listeners;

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
    // 注意：该记录只用于 AI 条件（不参与战斗数值计算），读写均在 battle owner 线程内完成。
    private final long[] hurtTimesMillis = new long[16];

    private final int[] hurtAmounts = new int[16];

    /** 伤害来源类型：1 任意/未知, 2 兵, 3 英雄, 4 建筑（对齐 RobotAICfg 80013 参数语义） */
    private final int[] hurtSourceTypes = new int[16];

    /** 伤害来源 objGuid（用于 80020/80021 追溯“最近攻击友军的英雄”）。 */
    private final long[] hurtAttackerObjGuids = new long[16];

    private int hurtRecordPos = 0;

    private double healthRecoverAccumulator = 0;

    private double manaRecoverAccumulator = 0;

    // 护盾（吸收伤害）：与 BUFF/DEBUFF 不同，护盾需要接入最终扣血链路。
    private int shieldValue = 0;

    /** 0 表示无护盾；>0 表示护盾到期时间戳（ms）。 */
    private long shieldExpireTimeMillis = 0;

    // Getter和Setter方法

    /**
     * 构造函数
     */
    public GameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed) {
        this(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed, null);
    }

    public GameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed,
        BattleCapabilityBundle battleSession) {
        super(objectId, objectType, camp);
        this.battleSession = battleSession;
        this.combatAccess = battleSession;
        this.movementAccess = battleSession;
        this.behaviorAccess = battleSession;
        this.unitLookup = battleSession;
        this.unitSpace = battleSession;
        this.messageGateway = battleSession;
        this.playerIntent = battleSession;
        this.identity = battleSession;
        this.configLookup = battleSession;
        this.robotSkillMemory = battleSession;
        this.effectChain = battleSession;
        this.lifecycle = battleSession;
        this.notifyGateway = battleSession;
        this.outbound = battleSession;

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

    // ==================== 护盾（吸收伤害） ====================

    // ==================== 技能系统支持方法 ====================

    // Buff管理器
    private BuffManagerAccess buffManager;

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

    // Setter方法

    // ===== 位置相关方法 =====

}

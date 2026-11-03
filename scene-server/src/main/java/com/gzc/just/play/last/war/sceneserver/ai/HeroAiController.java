package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄 AI 组件：对齐 C++ {@code CSSAI_Hero}。
 *
 * <p>C++ 里英雄的自动普攻状态挂在 {@code CSSAI_Hero} 上（{@code m_ifAutoAttack}、
 * {@code m_eAttackState}、{@code m_tLastCheckMoveTarTime}、{@code m_ifStandAttack}、
 * {@code m_pWantUseSkill}），而不是 {@code CSSBattle} 的按玩家索引表。
 * Java 此前没有这一层，只能把状态放进 battle 级 service 的 {@code Map<playerGuid, ...>}；
 * 本类即为补上该层后的归属点，状态以扁平字段直接承载，不再额外包一层运行态对象。
 *
 * <p>生命周期随英雄单位：单位移除后本组件及其状态一并不可达，
 * 不再需要 battle 级 service 手工清理。
 */
public class HeroAiController {

    /** 自动普攻两态：对齐 C++ {@code m_eAttackState}（{@code eAttackState_Pursue} 等）。 */
    public enum AttackState {
        PURSUE, USE_SKILL
    }

    /** 所属英雄（对齐 C++ {@code CSSAI::m_pcGU}）。 */
    private final Hero owner;

    // ---- 自动普攻：对齐 C++ m_ifAutoAttack / m_eAttackState / m_tLastCheckMoveTarTime ----

    /** 是否处于自动普攻流程：对齐 C++ {@code m_ifAutoAttack}。 */
    private boolean autoAttacking;

    /** 自动普攻目标 objguid。 */
    private long autoAttackTargetObjGuid;

    /** 进入自动普攻的时刻（毫秒）。 */
    private long autoAttackStartedAtMillis;

    /** 自动普攻当前两态：对齐 C++ {@code m_eAttackState}。 */
    private AttackState attackState = AttackState.PURSUE;

    /** 最近一次追击目标点 X。 */
    private double autoAttackTargetX;

    /** 最近一次追击目标点 Z。 */
    private double autoAttackTargetZ;

    /** 最近一次发起追击移动的时刻（毫秒）：对齐 C++ {@code m_tLastCheckMoveTarTime}。 */
    private long autoAttackMoveIssueMillis;

    // ---- 站立普攻尾窗：对齐 C++ m_ifStandAttack ----

    /** 是否处于站立普攻尾窗：对齐 C++ {@code m_ifStandAttack}。 */
    private boolean standAttacking;

    /** 进入 / 最近刷新站立普攻尾窗的时刻（毫秒）。 */
    private long standAttackStartedAtMillis;

    // ---- 追击施法：对齐 C++ m_pWantUseSkill 与 m_pcMoveTarPos ----

    /** 是否存在待追击施放的技能：对齐 C++ {@code m_pWantUseSkill != NULL}。 */
    private boolean chasingSkill;

    /** 待追击施放的技能 ID。 */
    private int chaseSkillId;

    /** 追击施法目标 objguid。 */
    private long chaseTargetObjGuid;

    /** 追击目标点 X：对齐 C++ {@code m_pcMoveTarPos}。 */
    private double chaseTargetX;

    /** 追击目标点 Z：对齐 C++ {@code m_pcMoveTarPos}。 */
    private double chaseTargetZ;

    /** 最近一次发起追击移动的时刻（毫秒）。 */
    private long chaseMoveIssueMillis;

    /**
     * 构造英雄 AI 组件。
     *
     * @param owner 所属英雄单位
     */
    public HeroAiController(Hero owner) {
        this.owner = owner;
    }

    /**
     * 返回所属英雄单位。
     *
     * @return 所属英雄
     */
    public Hero getOwner() {
        return owner;
    }

    // ---- 自动普攻 ----

    /**
     * 返回是否处于自动普攻流程。
     *
     * @return 处于自动普攻流程时返回 true
     */
    public boolean isAutoAttacking() {
        return autoAttacking;
    }

    /**
     * 返回自动普攻目标 objguid。
     *
     * @return 目标 objguid；未处于自动普攻时为 0
     */
    public long getAutoAttackTargetObjGuid() {
        return autoAttackTargetObjGuid;
    }

    /**
     * 返回进入自动普攻的时刻。
     *
     * @return 进入时刻（毫秒）
     */
    public long getAutoAttackStartedAtMillis() {
        return autoAttackStartedAtMillis;
    }

    /**
     * 返回自动普攻当前两态。
     *
     * @return 追击态或起手态
     */
    public AttackState getAttackState() {
        return attackState;
    }

    /**
     * 返回最近一次追击目标点 X。
     *
     * @return 目标点 X
     */
    public double getAutoAttackTargetX() {
        return autoAttackTargetX;
    }

    /**
     * 返回最近一次追击目标点 Z。
     *
     * @return 目标点 Z
     */
    public double getAutoAttackTargetZ() {
        return autoAttackTargetZ;
    }

    /**
     * 返回最近一次发起追击移动的时刻。
     *
     * @return 毫秒时间戳
     */
    public long getAutoAttackMoveIssueMillis() {
        return autoAttackMoveIssueMillis;
    }

    /**
     * 进入自动普攻流程（对齐 C++ {@code CSSAI_Hero::AskStartAutoAttack} 的初始化分支：
     * {@code m_ifAutoAttack = TRUE} 并重置 {@code m_eAttackState = eAttackState_Pursue}、
     * {@code m_tLastCheckMoveTarTime = 0}）。
     *
     * @param targetObjGuid 自动普攻目标 objguid；小于等于 0 表示退出自动普攻
     * @param nowMillis     进入时刻（毫秒）
     */
    public void startAutoAttack(long targetObjGuid, long nowMillis) {
        if (targetObjGuid <= 0) {
            stopAutoAttack();
            return;
        }
        this.autoAttacking = true;
        this.autoAttackTargetObjGuid = targetObjGuid;
        this.autoAttackStartedAtMillis = Math.max(0L, nowMillis);
        this.attackState = AttackState.PURSUE;
        this.autoAttackTargetX = 0d;
        this.autoAttackTargetZ = 0d;
        this.autoAttackMoveIssueMillis = 0L;
    }

    /**
     * 切换自动普攻目标并回到追击态。
     *
     * @param targetObjGuid 新的自动普攻目标 objguid
     * @param nowMillis     切换时刻（毫秒）
     */
    public void retargetAutoAttack(long targetObjGuid, long nowMillis) {
        this.autoAttackTargetObjGuid = targetObjGuid;
        this.autoAttackStartedAtMillis = Math.max(0L, nowMillis);
        this.attackState = AttackState.PURSUE;
        this.autoAttackTargetX = 0d;
        this.autoAttackTargetZ = 0d;
        this.autoAttackMoveIssueMillis = 0L;
    }

    /**
     * 进入追击态并记录目标点。
     *
     * @param targetX 目标点 X
     * @param targetZ 目标点 Z
     */
    public void enterPursue(double targetX, double targetZ) {
        this.attackState = AttackState.PURSUE;
        this.autoAttackTargetX = targetX;
        this.autoAttackTargetZ = targetZ;
    }

    /**
     * 记录一次追击移动已下发。
     *
     * @param targetX   目标点 X
     * @param targetZ   目标点 Z
     * @param nowMillis 下发时刻（毫秒）
     */
    public void markAutoAttackMoveIssued(double targetX, double targetZ, long nowMillis) {
        this.attackState = AttackState.PURSUE;
        this.autoAttackTargetX = targetX;
        this.autoAttackTargetZ = targetZ;
        this.autoAttackMoveIssueMillis = Math.max(0L, nowMillis);
    }

    /** 进入起手态（已进入普攻距离，停止移动准备放技能）。 */
    public void enterUseSkill() {
        this.attackState = AttackState.USE_SKILL;
    }

    /** 退出自动普攻流程（对齐 C++ {@code m_ifAutoAttack = FALSE}）。 */
    public void stopAutoAttack() {
        this.autoAttacking = false;
        this.autoAttackTargetObjGuid = 0L;
        this.autoAttackStartedAtMillis = 0L;
        this.attackState = AttackState.PURSUE;
        this.autoAttackTargetX = 0d;
        this.autoAttackTargetZ = 0d;
        this.autoAttackMoveIssueMillis = 0L;
    }

    // ---- 站立普攻尾窗 ----

    /**
     * 返回是否处于站立普攻尾窗。
     *
     * @return 处于尾窗时返回 true
     */
    public boolean isStandAttacking() {
        return standAttacking;
    }

    /**
     * 返回进入 / 最近刷新站立普攻尾窗的时刻。
     *
     * @return 毫秒时间戳
     */
    public long getStandAttackStartedAtMillis() {
        return standAttackStartedAtMillis;
    }

    /**
     * 进入或刷新站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = TRUE}）。
     *
     * <p>已在尾窗内时只刷新时间戳。
     *
     * @param nowMillis 进入 / 刷新时刻（毫秒）
     */
    public void enterStandAttack(long nowMillis) {
        this.standAttacking = true;
        this.standAttackStartedAtMillis = Math.max(0L, nowMillis);
    }

    /** 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）。 */
    public void stopStandAttack() {
        this.standAttacking = false;
        this.standAttackStartedAtMillis = 0L;
    }

    // ---- 追击施法 ----

    /**
     * 返回是否存在待追击施放的技能。
     *
     * @return 存在时返回 true
     */
    public boolean isChasingSkill() {
        return chasingSkill;
    }

    /**
     * 返回待追击施放的技能 ID。
     *
     * @return 技能 ID；无追击施法时为 0
     */
    public int getChaseSkillId() {
        return chaseSkillId;
    }

    /**
     * 返回追击施法目标 objguid。
     *
     * @return 目标 objguid；无追击施法时为 0
     */
    public long getChaseTargetObjGuid() {
        return chaseTargetObjGuid;
    }

    /**
     * 返回追击目标点 X。
     *
     * @return 目标点 X
     */
    public double getChaseTargetX() {
        return chaseTargetX;
    }

    /**
     * 返回追击目标点 Z。
     *
     * @return 目标点 Z
     */
    public double getChaseTargetZ() {
        return chaseTargetZ;
    }

    /**
     * 返回最近一次发起追击移动的时刻。
     *
     * @return 毫秒时间戳
     */
    public long getChaseMoveIssueMillis() {
        return chaseMoveIssueMillis;
    }

    /**
     * 进入追击施法（对齐 C++ {@code m_pWantUseSkill = pSkill} 与 {@code m_pcMoveTarPos} 的赋值）。
     *
     * <p>入参不合法时等价于清除：对齐 C++ 里取不到技能或目标时不建立追击态的行为。
     *
     * @param skillId       待施放的技能 ID
     * @param targetObjGuid 追击目标 objguid
     * @param targetX       追击目标点 X
     * @param targetZ       追击目标点 Z
     * @param nowMillis     进入时刻（毫秒）
     */
    public void startSkillChase(int skillId, long targetObjGuid, double targetX, double targetZ, long nowMillis) {
        if (skillId <= 0 || targetObjGuid <= 0) {
            stopSkillChase();
            return;
        }
        this.chasingSkill = true;
        this.chaseSkillId = skillId;
        this.chaseTargetObjGuid = targetObjGuid;
        this.chaseTargetX = targetX;
        this.chaseTargetZ = targetZ;
        this.chaseMoveIssueMillis = Math.max(0L, nowMillis);
    }

    /**
     * 刷新追击目标点与追击发起时间（对齐 C++ 追击心跳里更新 {@code m_pcMoveTarPos}）。
     *
     * @param targetX   新的追击目标点 X
     * @param targetZ   新的追击目标点 Z
     * @param nowMillis 本次发起追击的时刻（毫秒）
     */
    public void refreshSkillChaseMoveTarget(double targetX, double targetZ, long nowMillis) {
        this.chaseTargetX = targetX;
        this.chaseTargetZ = targetZ;
        this.chaseMoveIssueMillis = Math.max(0L, nowMillis);
    }

    /** 退出追击施法（对齐 C++ {@code StopWantUseSkill}）。 */
    public void stopSkillChase() {
        this.chasingSkill = false;
        this.chaseSkillId = 0;
        this.chaseTargetObjGuid = 0L;
        this.chaseTargetX = 0d;
        this.chaseTargetZ = 0d;
        this.chaseMoveIssueMillis = 0L;
    }
}

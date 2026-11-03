package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroSkillChaseRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroStandAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄 AI 组件：对齐 C++ {@code CSSAI_Hero}。
 *
 * <p>C++ 里英雄的自动普攻状态挂在 {@code CSSAI_Hero} 上（{@code m_ifAutoAttack}、
 * {@code m_eAttackState}、{@code m_tLastCheckMoveTarTime}、{@code m_ifStandAttack}），
 * 而不是 {@code CSSBattle} 的按玩家索引表。Java 此前没有这一层，
 * 只能把状态放进 battle 级 service 的 {@code Map<playerGuid, ...>}，
 * 本类即为补上该层后的归属点。
 *
 * <p>生命周期随英雄单位：单位移除后本组件及其运行态一并不可达，
 * 不再需要 battle 级 service 手工清理。
 */
public final class HeroAiController {

    /** 本组件的所属英雄（对齐 C++ CSSAI::m_pcGU）。 */
    private final Hero owner;

    /**
     * 自动普攻运行态。
     *
     * <p>对齐 C++ {@code CSSAI_Hero::m_ifAutoAttack} 及其伴随的 {@code m_eAttackState} /
     * {@code m_tLastCheckMoveTarTime}；为 null 表示未处于自动普攻流程。
     */
    private HeroAutoAttackRuntime autoAttack;

    /**
     * 站立普攻尾窗运行态。
     *
     * <p>对齐 C++ {@code CSSAI_Hero::m_ifStandAttack}：仅标记最近一次站立普攻链仍处于
     * release / cooldown 尾窗中，不承载追击与切目标；为 null 表示不在尾窗内。
     */
    private HeroStandAttackRuntime standAttack;

    /**
     * 追击施法运行态（“想放技能但当前距离不够”的持续追击）。
     *
     * <p>对齐 C++ {@code CSSAI_Hero::m_pWantUseSkill} 及其伴随的 {@code m_pcMoveTarPos}；
     * 为 null 表示没有待追击施放的技能。
     */
    private HeroSkillChaseRuntime skillChase;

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

    /**
     * 返回自动普攻运行态。
     *
     * @return 自动普攻运行态；未处于自动普攻流程时返回 null
     */
    public HeroAutoAttackRuntime getAutoAttack() {
        return autoAttack;
    }

    /**
     * 进入自动普攻流程（对齐 C++ {@code CSSAI_Hero::AskStartAutoAttack} 的初始化分支）。
     *
     * <p>每次调用都重建运行态，等价于 C++ 里 {@code m_ifAutoAttack = TRUE} 并重置
     * {@code m_eAttackState = eAttackState_Pursue}、{@code m_tLastCheckMoveTarTime = 0}。
     *
     * @param targetObjGuid 自动普攻目标 objguid；小于等于 0 表示退出自动普攻
     * @param nowMillis     进入时刻（毫秒）
     */
    public void setAutoAttack(long targetObjGuid, long nowMillis) {
        if (targetObjGuid <= 0) {
            clearAutoAttack();
            return;
        }
        this.autoAttack = new HeroAutoAttackRuntime(targetObjGuid, nowMillis);
    }

    /**
     * 退出自动普攻流程（对齐 C++ {@code m_ifAutoAttack = FALSE}）。
     */
    public void clearAutoAttack() {
        this.autoAttack = null;
    }

    /**
     * 返回站立普攻尾窗运行态。
     *
     * @return 站立普攻运行态；不在尾窗内时返回 null
     */
    public HeroStandAttackRuntime getStandAttack() {
        return standAttack;
    }

    /**
     * 进入或刷新站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = TRUE}）。
     *
     * <p>已处于尾窗内时只刷新时间戳，保持同一个运行态实例。
     *
     * @param nowMillis 进入 / 刷新时刻（毫秒）
     */
    public void setStandAttack(long nowMillis) {
        if (standAttack == null) {
            this.standAttack = new HeroStandAttackRuntime(nowMillis);
            return;
        }
        standAttack.refresh(nowMillis);
    }

    /**
     * 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）。
     */
    public void clearStandAttack() {
        this.standAttack = null;
    }

    /**
     * 返回追击施法运行态。
     *
     * @return 追击施法运行态；没有待追击施放的技能时返回 null
     */
    public HeroSkillChaseRuntime getSkillChase() {
        return skillChase;
    }

    /**
     * 进入追击施法（对齐 C++ {@code m_pWantUseSkill = pSkill} 与 {@code m_pcMoveTarPos} 的赋值）。
     *
     * <p>入参不合法时等价于清除：对齐 C++ 里取不到技能或目标时不建立追击态的行为。
     *
     * @param skillId        待施放的技能 ID
     * @param targetObjGuid  追击目标 objguid
     * @param targetX        追击目标点 X（对齐 C++ {@code m_pcMoveTarPos}）
     * @param targetZ        追击目标点 Z
     * @param nowMillis      进入时刻（毫秒）
     */
    public void setSkillChase(int skillId, long targetObjGuid, double targetX, double targetZ, long nowMillis) {
        if (skillId <= 0 || targetObjGuid <= 0) {
            clearSkillChase();
            return;
        }
        this.skillChase = new HeroSkillChaseRuntime(skillId, targetObjGuid, targetX, targetZ, nowMillis);
    }

    /**
     * 刷新追击目标点与追击发起时间（对齐 C++ 追击心跳里更新 {@code m_pcMoveTarPos}）。
     *
     * @param targetX   新的追击目标点 X
     * @param targetZ   新的追击目标点 Z
     * @param nowMillis 本次发起追击的时刻（毫秒）
     */
    public void refreshSkillChaseMoveTarget(double targetX, double targetZ, long nowMillis) {
        if (skillChase != null) {
            skillChase.updateMoveTarget(targetX, targetZ, nowMillis);
        }
    }

    /**
     * 退出追击施法（对齐 C++ {@code StopWantUseSkill}）。
     */
    public void clearSkillChase() {
        this.skillChase = null;
    }
}

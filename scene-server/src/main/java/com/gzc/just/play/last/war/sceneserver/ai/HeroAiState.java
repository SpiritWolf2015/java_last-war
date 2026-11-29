package com.gzc.just.play.last.war.sceneserver.ai;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄 AI 运行态：对齐 C++ {@code CSSAI_Hero} 的自动普攻 / 站立普攻 / 追击施法状态。
 *
 * <p>C++ 里英雄的自动普攻状态挂在 {@code CSSAI_Hero} 上（{@code m_ifAutoAttack}、
 * {@code m_eAttackState}、{@code m_tLastCheckMoveTarTime}、{@code m_ifStandAttack}、
 * {@code m_pWantUseSkill}），而不是 {@code CSSBattle} 的按玩家索引表。
 *
 * <p>状态字段由 Lombok 生成访问器，状态变更逻辑由 {@link HeroAiStateUtils} 承载
 * （规则 4.1.1 POJO 贫血、4.1.2 J2/J3）。生命周期随英雄单位：单位移除后本状态
 * 及其数据一并不可达，不再需要 battle 级 service 手工清理。
 */
@Getter
@Setter
public class HeroAiState implements InBattlePojo {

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
     * 构造英雄 AI 运行态。
     *
     * @param owner 所属英雄单位
     */
    public HeroAiState(Hero owner) {
        this.owner = owner;
    }
}

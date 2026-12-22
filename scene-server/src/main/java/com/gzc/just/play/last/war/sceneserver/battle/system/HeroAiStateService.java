package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorConsts;
import com.gzc.just.play.last.war.sceneserver.ai.AttackState;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 英雄 AI 运行态的状态变更逻辑：承载从 {@link HeroAiState} / {@link HeroRobotAiState}
 * 迁出的 15 个方法（规则 4.1.1 POJO 贫血、4.1.2 J1）。
 *
 * <p>全部为静态工具方法，第一个参数是运行态实例；方法体逐字保留 C++ 对齐语义
 * （含 {@code Math.max} 归一化、目标合法性兜底与 <clinit> 无关的时间戳写入）。
 * 本类不声明四层契约，按项目既有 {@code *Utils} 形态承载 POJO 逻辑。
 */
@BattleScope
public class HeroAiStateService implements InBattleService {
    @Inject
    public HeroAiStateService() {
    }

    /** 对齐 C++ battle actor 100ms 心跳：机器人行为树总驱动不应比基线更粗。 */
    // ---- 自动普攻 ----

    /**
     * 进入自动普攻流程（对齐 C++ {@code CSSAI_Hero::AskStartAutoAttack} 的初始化分支：
     * {@code m_ifAutoAttack = TRUE} 并重置 {@code m_eAttackState = eAttackState_Pursue}、
     * {@code m_tLastCheckMoveTarTime = 0}）。
     *
     * @param state          英雄 AI 运行态
     * @param targetObjGuid  自动普攻目标 objguid；小于等于 0 表示退出自动普攻
     * @param nowMillis      进入时刻（毫秒）
     */
    public static void startAutoAttack(HeroAiState state, long targetObjGuid, long nowMillis) {
        if (targetObjGuid <= 0) {
            stopAutoAttack(state);
            return;
        }
        state.setAutoAttacking(true);
        state.setAutoAttackTargetObjGuid(targetObjGuid);
        state.setAutoAttackStartedAtMillis(Math.max(0L, nowMillis));
        state.setAttackState(AttackState.PURSUE);
        state.setAutoAttackTargetX(0d);
        state.setAutoAttackTargetZ(0d);
        state.setAutoAttackMoveIssueMillis(0L);
    }

    /**
     * 切换自动普攻目标并回到追击态。
     *
     * @param state          英雄 AI 运行态
     * @param targetObjGuid  新的自动普攻目标 objguid
     * @param nowMillis      切换时刻（毫秒）
     */
    public static void retargetAutoAttack(HeroAiState state, long targetObjGuid, long nowMillis) {
        state.setAutoAttackTargetObjGuid(targetObjGuid);
        state.setAutoAttackStartedAtMillis(Math.max(0L, nowMillis));
        state.setAttackState(AttackState.PURSUE);
        state.setAutoAttackTargetX(0d);
        state.setAutoAttackTargetZ(0d);
        state.setAutoAttackMoveIssueMillis(0L);
    }

    /**
     * 进入追击态并记录目标点。
     *
     * @param state     英雄 AI 运行态
     * @param targetX   目标点 X
     * @param targetZ   目标点 Z
     */
    public static void enterPursue(HeroAiState state, double targetX, double targetZ) {
        state.setAttackState(AttackState.PURSUE);
        state.setAutoAttackTargetX(targetX);
        state.setAutoAttackTargetZ(targetZ);
    }

    /**
     * 记录一次追击移动已下发。
     *
     * @param state      英雄 AI 运行态
     * @param targetX    目标点 X
     * @param targetZ    目标点 Z
     * @param nowMillis  下发时刻（毫秒）
     */
    public static void markAutoAttackMoveIssued(HeroAiState state, double targetX, double targetZ,
        long nowMillis) {
        state.setAttackState(AttackState.PURSUE);
        state.setAutoAttackTargetX(targetX);
        state.setAutoAttackTargetZ(targetZ);
        state.setAutoAttackMoveIssueMillis(Math.max(0L, nowMillis));
    }

    /**
     * 进入起手态（已进入普攻距离，停止移动准备放技能）。
     *
     * @param state 英雄 AI 运行态
     */
    public static void enterUseSkill(HeroAiState state) {
        state.setAttackState(AttackState.USE_SKILL);
    }

    /**
     * 退出自动普攻流程（对齐 C++ {@code m_ifAutoAttack = FALSE}）。
     *
     * @param state 英雄 AI 运行态
     */
    public static void stopAutoAttack(HeroAiState state) {
        state.setAutoAttacking(false);
        state.setAutoAttackTargetObjGuid(0L);
        state.setAutoAttackStartedAtMillis(0L);
        state.setAttackState(AttackState.PURSUE);
        state.setAutoAttackTargetX(0d);
        state.setAutoAttackTargetZ(0d);
        state.setAutoAttackMoveIssueMillis(0L);
    }

    // ---- 站立普攻尾窗 ----

    /**
     * 进入或刷新站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = TRUE}）；已在尾窗内时只刷新时间戳。
     *
     * @param state      英雄 AI 运行态
     * @param nowMillis  进入 / 刷新时刻（毫秒）
     */
    public static void enterStandAttack(HeroAiState state, long nowMillis) {
        state.setStandAttacking(true);
        state.setStandAttackStartedAtMillis(Math.max(0L, nowMillis));
    }

    /**
     * 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）。
     *
     * @param state 英雄 AI 运行态
     */
    public static void stopStandAttack(HeroAiState state) {
        state.setStandAttacking(false);
        state.setStandAttackStartedAtMillis(0L);
    }

    // ---- 追击施法 ----

    /**
     * 进入追击施法（对齐 C++ {@code m_pWantUseSkill = pSkill} 与 {@code m_pcMoveTarPos} 的赋值）。
     * 入参不合法时等价于清除：对齐 C++ 里取不到技能或目标时不建立追击态的行为。
     *
     * @param state          英雄 AI 运行态
     * @param skillId        待施放的技能 ID
     * @param targetObjGuid  追击目标 objguid
     * @param targetX        追击目标点 X
     * @param targetZ        追击目标点 Z
     * @param nowMillis      进入时刻（毫秒）
     */
    public static void startSkillChase(HeroAiState state, int skillId, long targetObjGuid,
        double targetX, double targetZ, long nowMillis) {
        if (skillId <= 0 || targetObjGuid <= 0) {
            stopSkillChase(state);
            return;
        }
        state.setChasingSkill(true);
        state.setChaseSkillId(skillId);
        state.setChaseTargetObjGuid(targetObjGuid);
        state.setChaseTargetX(targetX);
        state.setChaseTargetZ(targetZ);
        state.setChaseMoveIssueMillis(Math.max(0L, nowMillis));
    }

    /**
     * 刷新追击目标点与追击发起时间（对齐 C++ 追击心跳里更新 {@code m_pcMoveTarPos}）。
     *
     * @param state      英雄 AI 运行态
     * @param targetX    新的追击目标点 X
     * @param targetZ    新的追击目标点 Z
     * @param nowMillis  本次发起追击的时刻（毫秒）
     */
    public static void refreshSkillChaseMoveTarget(HeroAiState state, double targetX,
        double targetZ, long nowMillis) {
        state.setChaseTargetX(targetX);
        state.setChaseTargetZ(targetZ);
        state.setChaseMoveIssueMillis(Math.max(0L, nowMillis));
    }

    /**
     * 退出追击施法（对齐 C++ {@code StopWantUseSkill}）。
     *
     * @param state 英雄 AI 运行态
     */
    public static void stopSkillChase(HeroAiState state) {
        state.setChasingSkill(false);
        state.setChaseSkillId(0);
        state.setChaseTargetObjGuid(0L);
        state.setChaseTargetX(0d);
        state.setChaseTargetZ(0d);
        state.setChaseMoveIssueMillis(0L);
    }

    // ---- 机器人按路径移动与行为树 ----

    /**
     * 停掉行为树（玩家离场时对齐原有的「移除行为树即停止驱动」行为）。
     *
     * @param state 机器人英雄 AI 运行态
     */
    public static void clearBehaviorTree(HeroRobotAiState state) {
        state.setBehaviorTree(null);
    }

    /**
     * 进入按路径移动（对齐 C++ {@code CSSAI_HeroRobot::MoveByPath}）。
     *
     * @param state      机器人英雄 AI 运行态
     * @param pathIndex  已选路径编号
     * @param nodeIndex  当前路径节点
     * @param forward    路径方向是否为向前
     * @param nowMillis  本次发起移动的时刻（毫秒）
     */
    public static void startMoveByPath(HeroRobotAiState state, int pathIndex, int nodeIndex,
        boolean forward, long nowMillis) {
        if (pathIndex < 0 || nodeIndex < 0) {
            stopMoveByPath(state);
            return;
        }
        state.setMovingByPath(true);
        state.setPathIndex(pathIndex);
        state.setNodeIndex(nodeIndex);
        state.setPathForward(forward);
        state.setPathMoveIssueMillis(Math.max(0L, nowMillis));
    }

    /**
     * 退出按路径移动（对齐 C++ {@code m_bIfMoveByPath = FALSE}）。
     *
     * @param state 机器人英雄 AI 运行态
     */
    public static void stopMoveByPath(HeroRobotAiState state) {
        state.setMovingByPath(false);
        state.setPathIndex(0);
        state.setNodeIndex(0);
        state.setPathForward(false);
        state.setPathMoveIssueMillis(0L);
    }

    /**
     * 驱动一次行为树心跳（对齐 C++ {@code CSSAI_HeroRobot::HeartBeat}）。
     *
     * <p>内含 100ms 节流与 owner 存活校验：单位已死亡 / 销毁 / 未激活时不驱动。
     *
     * @param state      机器人英雄 AI 运行态
     * @param nowMillis  当前毫秒时间戳
     */
    public static void tickBehaviorTree(HeroRobotAiState state, long nowMillis) {
        BehaviorTree tree = state.getBehaviorTree();
        if (tree == null) {
            return;
        }
        if (nowMillis - state.getLastTickMillis() < AiBehaviorConsts.AI_TICK_INTERVAL_MS) {
            return;
        }
        GameUnit owner = tree.getOwner();
        if (owner == null || owner.isDead() || owner.isDestroyed() || !owner.isActive()) {
            return;
        }
        tree.tick(nowMillis);
        state.setLastTickMillis(nowMillis);
    }
}

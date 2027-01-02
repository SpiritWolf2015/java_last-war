package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorConsts;
import com.gzc.just.play.last.war.sceneserver.ai.AttackState;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao;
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
public final class HeroAiStateService implements InBattleService {
    /** pojo 具名入口，由编译期图注入。 */
    private final HeroAiStateWriteDao heroAiStateWriteDao;

    @Inject
    public HeroAiStateService(HeroAiStateWriteDao heroAiStateWriteDao) {
        this.heroAiStateWriteDao = heroAiStateWriteDao;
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
    public void startAutoAttack(HeroAiState state, long targetObjGuid, long nowMillis) {
        if (targetObjGuid <= 0) {
            stopAutoAttack(state);
            return;
        }
        heroAiStateWriteDao.setAutoAttacking(state, true);
        heroAiStateWriteDao.setAutoAttackTargetObjGuid(state, targetObjGuid);
        heroAiStateWriteDao.setAutoAttackStartedAtMillis(state, Math.max(0L, nowMillis));
        heroAiStateWriteDao.setAttackState(state, AttackState.PURSUE);
        heroAiStateWriteDao.setAutoAttackTargetX(state, 0d);
        heroAiStateWriteDao.setAutoAttackTargetZ(state, 0d);
        heroAiStateWriteDao.setAutoAttackMoveIssueMillis(state, 0L);
    }

    /**
     * 切换自动普攻目标并回到追击态。
     *
     * @param state          英雄 AI 运行态
     * @param targetObjGuid  新的自动普攻目标 objguid
     * @param nowMillis      切换时刻（毫秒）
     */
    public void retargetAutoAttack(HeroAiState state, long targetObjGuid, long nowMillis) {
        heroAiStateWriteDao.setAutoAttackTargetObjGuid(state, targetObjGuid);
        heroAiStateWriteDao.setAutoAttackStartedAtMillis(state, Math.max(0L, nowMillis));
        heroAiStateWriteDao.setAttackState(state, AttackState.PURSUE);
        heroAiStateWriteDao.setAutoAttackTargetX(state, 0d);
        heroAiStateWriteDao.setAutoAttackTargetZ(state, 0d);
        heroAiStateWriteDao.setAutoAttackMoveIssueMillis(state, 0L);
    }

    /**
     * 进入追击态并记录目标点。
     *
     * @param state     英雄 AI 运行态
     * @param targetX   目标点 X
     * @param targetZ   目标点 Z
     */
    public void enterPursue(HeroAiState state, double targetX, double targetZ) {
        heroAiStateWriteDao.setAttackState(state, AttackState.PURSUE);
        heroAiStateWriteDao.setAutoAttackTargetX(state, targetX);
        heroAiStateWriteDao.setAutoAttackTargetZ(state, targetZ);
    }

    /**
     * 记录一次追击移动已下发。
     *
     * @param state      英雄 AI 运行态
     * @param targetX    目标点 X
     * @param targetZ    目标点 Z
     * @param nowMillis  下发时刻（毫秒）
     */
    public void markAutoAttackMoveIssued(HeroAiState state, double targetX, double targetZ,
        long nowMillis) {
        heroAiStateWriteDao.setAttackState(state, AttackState.PURSUE);
        heroAiStateWriteDao.setAutoAttackTargetX(state, targetX);
        heroAiStateWriteDao.setAutoAttackTargetZ(state, targetZ);
        heroAiStateWriteDao.setAutoAttackMoveIssueMillis(state, Math.max(0L, nowMillis));
    }

    /**
     * 进入起手态（已进入普攻距离，停止移动准备放技能）。
     *
     * @param state 英雄 AI 运行态
     */
    public void enterUseSkill(HeroAiState state) {
        heroAiStateWriteDao.setAttackState(state, AttackState.USE_SKILL);
    }

    /**
     * 退出自动普攻流程（对齐 C++ {@code m_ifAutoAttack = FALSE}）。
     *
     * @param state 英雄 AI 运行态
     */
    public void stopAutoAttack(HeroAiState state) {
        heroAiStateWriteDao.setAutoAttacking(state, false);
        heroAiStateWriteDao.setAutoAttackTargetObjGuid(state, 0L);
        heroAiStateWriteDao.setAutoAttackStartedAtMillis(state, 0L);
        heroAiStateWriteDao.setAttackState(state, AttackState.PURSUE);
        heroAiStateWriteDao.setAutoAttackTargetX(state, 0d);
        heroAiStateWriteDao.setAutoAttackTargetZ(state, 0d);
        heroAiStateWriteDao.setAutoAttackMoveIssueMillis(state, 0L);
    }

    // ---- 站立普攻尾窗 ----

    /**
     * 进入或刷新站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = TRUE}）；已在尾窗内时只刷新时间戳。
     *
     * @param state      英雄 AI 运行态
     * @param nowMillis  进入 / 刷新时刻（毫秒）
     */
    public void enterStandAttack(HeroAiState state, long nowMillis) {
        heroAiStateWriteDao.setStandAttacking(state, true);
        heroAiStateWriteDao.setStandAttackStartedAtMillis(state, Math.max(0L, nowMillis));
    }

    /**
     * 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）。
     *
     * @param state 英雄 AI 运行态
     */
    public void stopStandAttack(HeroAiState state) {
        heroAiStateWriteDao.setStandAttacking(state, false);
        heroAiStateWriteDao.setStandAttackStartedAtMillis(state, 0L);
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
    public void startSkillChase(HeroAiState state, int skillId, long targetObjGuid,
        double targetX, double targetZ, long nowMillis) {
        if (skillId <= 0 || targetObjGuid <= 0) {
            stopSkillChase(state);
            return;
        }
        heroAiStateWriteDao.setChasingSkill(state, true);
        heroAiStateWriteDao.setChaseSkillId(state, skillId);
        heroAiStateWriteDao.setChaseTargetObjGuid(state, targetObjGuid);
        heroAiStateWriteDao.setChaseTargetX(state, targetX);
        heroAiStateWriteDao.setChaseTargetZ(state, targetZ);
        heroAiStateWriteDao.setChaseMoveIssueMillis(state, Math.max(0L, nowMillis));
    }

    /**
     * 刷新追击目标点与追击发起时间（对齐 C++ 追击心跳里更新 {@code m_pcMoveTarPos}）。
     *
     * @param state      英雄 AI 运行态
     * @param targetX    新的追击目标点 X
     * @param targetZ    新的追击目标点 Z
     * @param nowMillis  本次发起追击的时刻（毫秒）
     */
    public void refreshSkillChaseMoveTarget(HeroAiState state, double targetX,
        double targetZ, long nowMillis) {
        heroAiStateWriteDao.setChaseTargetX(state, targetX);
        heroAiStateWriteDao.setChaseTargetZ(state, targetZ);
        heroAiStateWriteDao.setChaseMoveIssueMillis(state, Math.max(0L, nowMillis));
    }

    /**
     * 退出追击施法（对齐 C++ {@code StopWantUseSkill}）。
     *
     * @param state 英雄 AI 运行态
     */
    public void stopSkillChase(HeroAiState state) {
        heroAiStateWriteDao.setChasingSkill(state, false);
        heroAiStateWriteDao.setChaseSkillId(state, 0);
        heroAiStateWriteDao.setChaseTargetObjGuid(state, 0L);
        heroAiStateWriteDao.setChaseTargetX(state, 0d);
        heroAiStateWriteDao.setChaseTargetZ(state, 0d);
        heroAiStateWriteDao.setChaseMoveIssueMillis(state, 0L);
    }

    // ---- 机器人按路径移动与行为树 ----

    /**
     * 停掉行为树（玩家离场时对齐原有的「移除行为树即停止驱动」行为）。
     *
     * @param state 机器人英雄 AI 运行态
     */
    public void clearBehaviorTree(HeroRobotAiState state) {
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
    public void startMoveByPath(HeroRobotAiState state, int pathIndex, int nodeIndex,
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
    public void stopMoveByPath(HeroRobotAiState state) {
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
    public void tickBehaviorTree(HeroRobotAiState state, long nowMillis) {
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

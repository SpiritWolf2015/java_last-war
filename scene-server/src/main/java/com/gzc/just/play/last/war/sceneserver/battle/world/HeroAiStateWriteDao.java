package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AttackState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * 英雄 AI 运行态具名写入入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class HeroAiStateWriteDao implements InBattleDao {

    @Inject
    public HeroAiStateWriteDao() {
    }

    /** setAttackState 的具名入口。 */
    public void setAttackState(HeroAiState pojo, AttackState arg0) {
        pojo.setAttackState(arg0);
    }

    /** setAutoAttackMoveIssueMillis 的具名入口。 */
    public void setAutoAttackMoveIssueMillis(HeroAiState pojo, long arg0) {
        pojo.setAutoAttackMoveIssueMillis(arg0);
    }

    /** setAutoAttackStartedAtMillis 的具名入口。 */
    public void setAutoAttackStartedAtMillis(HeroAiState pojo, long arg0) {
        pojo.setAutoAttackStartedAtMillis(arg0);
    }

    /** setAutoAttackTargetObjGuid 的具名入口。 */
    public void setAutoAttackTargetObjGuid(HeroAiState pojo, long arg0) {
        pojo.setAutoAttackTargetObjGuid(arg0);
    }

    /** setAutoAttackTargetX 的具名入口。 */
    public void setAutoAttackTargetX(HeroAiState pojo, double arg0) {
        pojo.setAutoAttackTargetX(arg0);
    }

    /** setAutoAttackTargetZ 的具名入口。 */
    public void setAutoAttackTargetZ(HeroAiState pojo, double arg0) {
        pojo.setAutoAttackTargetZ(arg0);
    }

    /** setAutoAttacking 的具名入口。 */
    public void setAutoAttacking(HeroAiState pojo, boolean arg0) {
        pojo.setAutoAttacking(arg0);
    }

    /** setChaseMoveIssueMillis 的具名入口。 */
    public void setChaseMoveIssueMillis(HeroAiState pojo, long arg0) {
        pojo.setChaseMoveIssueMillis(arg0);
    }

    /** setChaseSkillId 的具名入口。 */
    public void setChaseSkillId(HeroAiState pojo, int arg0) {
        pojo.setChaseSkillId(arg0);
    }

    /** setChaseTargetObjGuid 的具名入口。 */
    public void setChaseTargetObjGuid(HeroAiState pojo, long arg0) {
        pojo.setChaseTargetObjGuid(arg0);
    }

    /** setChaseTargetX 的具名入口。 */
    public void setChaseTargetX(HeroAiState pojo, double arg0) {
        pojo.setChaseTargetX(arg0);
    }

    /** setChaseTargetZ 的具名入口。 */
    public void setChaseTargetZ(HeroAiState pojo, double arg0) {
        pojo.setChaseTargetZ(arg0);
    }

    /** setChasingSkill 的具名入口。 */
    public void setChasingSkill(HeroAiState pojo, boolean arg0) {
        pojo.setChasingSkill(arg0);
    }

    /** setStandAttackStartedAtMillis 的具名入口。 */
    public void setStandAttackStartedAtMillis(HeroAiState pojo, long arg0) {
        pojo.setStandAttackStartedAtMillis(arg0);
    }

    /** setStandAttacking 的具名入口。 */
    public void setStandAttacking(HeroAiState pojo, boolean arg0) {
        pojo.setStandAttacking(arg0);
    }
}

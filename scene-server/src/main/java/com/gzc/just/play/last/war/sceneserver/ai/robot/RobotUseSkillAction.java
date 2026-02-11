package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;


/**
 * 对齐 C++ `SSBTreeAct_UseSkill(90003)`：根据 PrepareSkill 选择的技能发起输入 Ask。
 * <p>
 * C++ 语义：
 * - parameters[0]=1：临时把锁定目标改成自己（对自己施法/回城等）
 * - parameters[0]=2：要求锁定目标为敌方
 * - parameters[0]=3：要求锁定目标为友方（"非敌方"）
 * - parameters[0]=4：不校验目标语义
 * <p>
 * 且当技能来自物品槽时：改走 `AskUseGoods(goodspos)`。
 */
public class RobotUseSkillAction extends ActionNode {

    private static final long USE_SKILL_COOLDOWN_MS = 450;

    /** 对齐 C++ `m_parameters[0]`：目标语义。 */
    private final int targetMode;

    private long lastUseAt = 0;

    public RobotUseSkillAction(String name) {
        this(name, 2);
    }

    public RobotUseSkillAction(String name, int targetMode) {
        super(name);
        this.targetMode = targetMode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        int skillId = mem.getSelectedSkillId();
        if (skillId <= 0) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();
        if (now - lastUseAt < USE_SKILL_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        Long oldLocked = session.getLockedTarget(playerGuid);

        SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        boolean okToUse;
        switch (targetMode) {
            case 1 -> {
                // 对齐 C++：临时把锁定目标改为自己，然后允许释放。
                session.setLockedTarget(playerGuid, unit.getObjectId());
                okToUse = !cfg.isRequiresTarget() || cfg.isCanTargetSelf();
            }
            case 4 -> {
                // "无条件"：不做阵营校验，但若技能需要目标，至少要求当前有锁定目标。
                if (!cfg.isRequiresTarget()) {
                    okToUse = true;
                } else {
                    Long locked = session.getLockedTarget(playerGuid);
                    GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                    okToUse = t != null && !t.isDead();
                }
            }
            case 2 -> {
                Long locked = session.getLockedTarget(playerGuid);
                GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                okToUse = (t != null && !t.isDead() && GameObjectCamp.isEnemy(unit.getCamp(), t.getCamp()))
                        && (!cfg.isRequiresTarget() || cfg.isCanTargetEnemy());
            }
            case 3 -> {
                Long locked = session.getLockedTarget(playerGuid);
                GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                okToUse = (t != null && !t.isDead() && !GameObjectCamp.isEnemy(unit.getCamp(), t.getCamp()))
                        && (!cfg.isRequiresTarget() || cfg.isCanTargetAlly() || cfg.isCanTargetSelf());
            }
            default -> okToUse = false;
        }


        if (!okToUse) {
            return Result.FAILURE;
        }

        int goodsPos = resolveGoodsPosIfAny(unit, skillId);
        if (goodsPos >= 0) {
            GCToSS.UseGoods msg = GCToSS.UseGoods.newBuilder().setGoodspos(goodsPos).build();
            session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE, msg.toByteArray());
        } else {
            GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder().setSkillid(skillId).build();
            session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray());
        }

        // 对齐 C++：如果临时改过锁定目标，释放后恢复。
        Long curLocked = session.getLockedTarget(playerGuid);
        if (oldLocked != null && oldLocked > 0 && curLocked != null && curLocked > 0 && !oldLocked.equals(curLocked)) {
            session.setLockedTarget(playerGuid, oldLocked);
        }

        lastUseAt = now;
        return Result.RUNNING;
    }

    /**
     * 对齐 C++ `Hero::GetGoodsSkillMap()`：如果该 skillId 来自物品槽，则返回 goodspos；否则返回 -1。
     */
    private static int resolveGoodsPosIfAny(GameUnit unit, int skillId) {
        if (!(unit instanceof Hero hero) || skillId <= 0) {
            return -1;
        }
        for (int pos = 0; pos < hero.getGoodsSlotSize(); pos++) {
            if (hero.getGoodsSkillIdAt(pos) == skillId && hero.getGoodsCountAt(pos) > 0) {
                return pos;
            }
        }
        return -1;
    }
}

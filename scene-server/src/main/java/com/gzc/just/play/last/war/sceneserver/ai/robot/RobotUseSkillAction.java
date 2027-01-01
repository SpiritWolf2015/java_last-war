package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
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

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final CampRelationService campRelationService;

    /** 英雄贫血化业务能力，由编译期图注入。 */
    private final HeroServiceAccess heroServiceAccess;

    /** 对齐 C++ `m_parameters[0]`：目标语义。 */
    private final int targetMode;

    public RobotUseSkillAction(String name, BattleAiNodeDeps deps) {
        this(name, 2, deps);
    }

    public RobotUseSkillAction(String name, int targetMode, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.gameUnitWriteDao = deps.getGameUnitWriteDao();
        this.campRelationService = deps.getCampRelationService();
        this.heroServiceAccess = deps.getHeroService();
        this.targetMode = targetMode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup lookup = unit.getBattleSession();
        BattleMessageGateway gateway = unit.getBattleSession();
        if (lookup == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Memory mem = RobotBtUtil.memoryOf(unit);
        if (mem == null) {
            return Result.FAILURE;
        }

        int skillId = mem.getSelectedSkillId();
        if (skillId <= 0) {
            return Result.FAILURE;
        }

        long oldLocked = unit.getLockedTargetObjGuid();

        SkillConfig cfg = RobotBtUtil.skillConfigOf(unit, configLookup).getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        boolean okToUse;
        var switchKey = targetMode;
        if (switchKey == 1) {
            // 对齐 C++：临时把锁定目标改为自己，然后允许释放。
            gameUnitWriteDao.setLockedTargetObjGuid(unit, unit.getObjectId());
            okToUse = !cfg.isRequiresTarget() || cfg.isCanTargetSelf();
        } else if (switchKey == 4) {
            // "无条件"：不做阵营校验，但若技能需要目标，至少要求当前有锁定目标。
            if (!cfg.isRequiresTarget()) {
                okToUse = true;
            } else {
                long locked = unit.getLockedTargetObjGuid();
                GameUnit t = (locked > 0) ? lookup.getUnit(locked) : null;
                okToUse = t != null && !t.isDead();
            }
        } else if (switchKey == 2) {
            long locked = unit.getLockedTargetObjGuid();
            GameUnit t = (locked > 0) ? lookup.getUnit(locked) : null;
            okToUse = (t != null && !t.isDead() && campRelationService.isEnemy(unit.getCamp(), t.getCamp()))
                && (!cfg.isRequiresTarget() || cfg.isCanTargetEnemy());
        } else if (switchKey == 3) {
            long locked = unit.getLockedTargetObjGuid();
            GameUnit t = (locked > 0) ? lookup.getUnit(locked) : null;
            okToUse = (t != null && !t.isDead() && !campRelationService.isEnemy(unit.getCamp(), t.getCamp()))
                && (!cfg.isRequiresTarget() || cfg.isCanTargetAlly() || cfg.isCanTargetSelf());
        } else {
            okToUse = false;
        }

        if (!okToUse) {
            return Result.FAILURE;
        }

        int goodsPos = resolveGoodsPosIfAny(unit, skillId);
        if (goodsPos >= 0) {
            GCToSS.UseGoods msg = GCToSS.UseGoods.newBuilder()
                .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods)
                .setGoodspos(goodsPos)
                .build();
            gateway.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE, msg.toByteArray());
        } else {
            GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder()
                .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill)
                .setSkillid(skillId)
                .build();
            gateway.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray());
        }

        // 对齐 C++：如果临时改过锁定目标，释放后恢复到原状；无原锁定时则清空。
        long curLocked = unit.getLockedTargetObjGuid();
        if (oldLocked != curLocked) {
            gameUnitWriteDao.setLockedTargetObjGuid(unit, oldLocked);
        }

        return Result.RUNNING;

    }

    /**
     * 对齐 C++ `Hero::GetGoodsSkillMap()`：如果该 skillId 来自物品槽，则返回 goodspos；否则返回 -1。
     */
    private int resolveGoodsPosIfAny(GameUnit unit, int skillId) {
        if (!(unit instanceof Hero hero) || skillId <= 0) {
            return -1;
        }
        for (int pos = 0; pos < heroServiceAccess.getGoodsSlotSize(hero); pos++) {
            if (heroServiceAccess.getGoodsSkillIdAt(hero, pos) == skillId
                && heroServiceAccess.getGoodsCountAt(hero, pos) > 0) {
                return pos;
            }
        }
        return -1;
    }
}

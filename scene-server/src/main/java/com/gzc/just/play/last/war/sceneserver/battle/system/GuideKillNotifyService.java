package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 引导战单位死亡击杀表现（移植 C++ {@code CSSGuideBattle::SetCaseDeadReasonInfo}，
 * {@code SceneServer/SSBattleMgr/SSGuideBattle.cpp:287-329}）。
 *
 * <p>由 {@code SSHero.cpp:2067} / {@code SSNPC.cpp:429} 的死亡虚调用触发；Java 侧等价入口为
 * {@code UnitBroadcastListener.onDead}。条件逐字对齐原件
 * {@code deadObj->IfHero() && pcReasonGO->IfHero() || deadObj->IfNPC_Building()}，
 * 命中时组 {@code GSToGC.GuideKillsInfo}(301) 并下发给战斗内真人玩家。</p>
 *
 * <p>原件循环里 {@code pInfo} 未下标化导致给第一个玩家重复下发的笔误 SHALL NOT 照抄，
 * 见 change {@code port-cpp-guide-battle-go-hall} 的 D6 与【待确认】。</p>
 */
@BattleScope
public class GuideKillNotifyService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideKillNotifyService.class);

    private final BattleGuideAccess guideAccess;

    private final BattleNotifyGateway notifyGateway;

    /**
     * 由 {@code @BattleScope} 编译期图经构造器注入窄接口，SHALL NOT 由 new 产生。
     *
     * @param guideAccess 引导战特化判定能力
     * @param notifyGateway 战斗内出站通知网关
     */
    @Inject
    public GuideKillNotifyService(BattleGuideAccess guideAccess, BattleNotifyGateway notifyGateway) {
        this.guideAccess = guideAccess;
        this.notifyGateway = notifyGateway;
    }

    /**
     * 单位死亡事件入口：仅引导战且条件命中时下发 301。
     *
     * @param unit 死亡单位（C++ {@code deadObj}）
     * @param killer 击杀者（C++ {@code pcReasonGO}）
     */
    public void onUnitDead(GameUnit unit, GameUnit killer) {
        if (unit == null || killer == null || !guideAccess.supportsGuideBattleSpecialization()) {
            return;
        }
        boolean heroKilledByHero = unit instanceof Hero && killer instanceof Hero;
        boolean buildingNpcDead = unit instanceof NPC && unit.getObjectType() == GameObjectType.BUILDING;
        if (!heroKilledByHero && !buildingNpcDead) {
            return;
        }
        GSToGC.GuideKillsInfo msg = GSToGC.GuideKillsInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromCS_GuideKillsInfo)
            .setGuid(killer.getObjectId())
            .setNpctype(unit.getObjectType().getCode())
            .build();
        notifyGateway.sendMsgToAllWatcher(msg, GuideKillConsts.MSG_ID_GUIDE_KILLS_INFO);
        LOGGER.info("[GUIDE_KILLS] dead objType={}, killerGuid={}", unit.getObjectType().getCode(),
            killer.getObjectId());
    }
}

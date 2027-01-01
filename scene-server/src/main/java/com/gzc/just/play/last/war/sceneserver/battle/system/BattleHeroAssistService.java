package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.function.LongFunction;
import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄助攻能力承载者：从 {@code BattleSession} 迁出 {@code addHeroAssist} 业务实现体。
 *
 * <p>对齐 C++ 助攻统计与 {@code GSToGC.HeroAssist} 单播：计算助攻数、写战绩、
 * 构造协议并下发给英雄主人。依赖均走窄接口，不反向依赖战斗根对象。
 */
@BattleScope
public class BattleHeroAssistService implements InBattleService {

    private final BattleUnitAccessFallbackService accessFallback;

    private final BattlePlayerLookup playerLookup;

    private final BattleUnitLookup unitLookup;

    private final BattleUnitEventBridgeService unitEventBridgeService;

    private final BattleUnicastOutbound unicastOutbound;

    /** 英雄状态具名更新入口，由编译期图注入。 */
    private final HeroWriteDao heroWriteDao;

    private LongFunction<BattleUserInfo> playerBattleStatsProvider;

    /**
     * 构造承载者。
     *
     * @param playerLookup 玩家查询（按英雄 objGuid 反查 playerGuid）
     * @param unitLookup 单位只读查询
     * @param unitEventBridgeService 单位事件桥接（记录助攻）
     * @param unicastOutbound 单播出口
     */
    @Inject
        public BattleHeroAssistService(BattlePlayerLookup playerLookup, BattleUnitLookup unitLookup,
                BattleUnitEventBridgeService unitEventBridgeService, BattleSeed seed,
            BattleUnitAccessFallbackService accessFallback, HeroWriteDao heroWriteDao) {
        this(playerLookup, unitLookup, unitEventBridgeService, seed.getBattleUnicastOutbound(),
            accessFallback, heroWriteDao);
    }

    public BattleHeroAssistService(BattlePlayerLookup playerLookup, BattleUnitLookup unitLookup,
                BattleUnitEventBridgeService unitEventBridgeService, BattleUnicastOutbound unicastOutbound,
            BattleUnitAccessFallbackService accessFallback, HeroWriteDao heroWriteDao) {
        this.heroWriteDao = heroWriteDao;
        this.playerLookup = playerLookup;
        this.unitLookup = unitLookup;
        this.unitEventBridgeService = unitEventBridgeService;
        this.unicastOutbound = unicastOutbound;
        this.accessFallback = accessFallback;
    }

    /** 同步玩家战绩提供者（装配期由根对象 setter 委托）。 */
    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> provider) {
        this.playerBattleStatsProvider = provider;
    }

    /** 记录英雄助攻并单播 HeroAssist 协议。 */
    public void addHeroAssist(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        Long playerGuid = playerLookup.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        Hero hero = unit instanceof Hero h ? h : null;
        BattleUserInfo playerStats = playerGuid != null && playerGuid > 0 && playerBattleStatsProvider != null
            ? playerBattleStatsProvider.apply(playerGuid) : null;

        int assistCount;
        if (playerStats != null) {
            unitEventBridgeService.recordAssist(playerStats);
            assistCount = Math.max(0, playerStats.getAssists());
            if (hero != null) {
                heroWriteDao.setAssistCount(hero, assistCount);
            }
        } else if (hero != null) {
            accessFallback.getBehaviorAccess(hero).addAssist(hero);
            assistCount = Math.max(0, hero.getAssistCount());
        } else {
            return;
        }

        if (playerGuid == null || playerGuid <= 0 || unicastOutbound == null) {
            return;
        }
        GSToGC.HeroAssist msg = GSToGC.HeroAssist.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroAssist)
            .setGuid(heroObjGuid)
            .setAssist(assistCount)
            .build();
        unicastOutbound.sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroAssist_VALUE,
            msg.toByteArray());
    }
}

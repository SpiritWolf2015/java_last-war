package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.FreeStateSyncBridge;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * battle 复活应用服务：由每场战斗对象图持有，负责复活编排与通知发送。
 */
@BattleScope
public class BattleRecoveryAppService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitTableDao gameUnitTableDao;

    private final HeroService heroService;

    private final GameObjectService gameObjectService;

    /** 本场通知服务：复活 / 买活成功 / 次数与英雄信息变更通知。 */
    private final BattleNotifyService notifyService;

    /** 本场能力发布承载者：英雄映射、单位与运行态查询、位置与信息变更入口。 */
    private final BattleCapabilityBundle capabilityBundle;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param notifyService 本场通知服务
     * @param capabilityBundle 本场能力发布承载者
     */
    @Inject
    public BattleRecoveryAppService(BattleNotifyService notifyService,
        BattleCapabilityBundle capabilityBundle,
        GameUnitQueryService gameUnitQueryService, GameUnitTableDao gameUnitTableDao,
        HeroService heroService, GameObjectService gameObjectService,
            BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitTableDao = gameUnitTableDao;
        this.heroService = heroService;
        this.gameObjectService = gameObjectService;
        this.notifyService = notifyService;
        this.capabilityBundle = capabilityBundle;
    }

    public void buyRebornHero(long userId, FreeStateSyncBridge freeStateSyncBridge) {
        runBuyRebornHero(userId, freeStateSyncBridge);
    }

    /**
     * 自动复活（对齐 C++ CSSHero::CheckDeadState 到 CSSBattle::AskRebornHero 的链路）。
     *
     * <p>与买活的区别：不校验金币与可购买次数、不扣费、不改购买档位、不发 BuyRebornSuccess。
     * 复活动作本身与买活一致（复位出生点与朝向、通知复活、满血、同步位置与状态）。</p>
     *
     * @param heroObjGuid  英雄 objGuid
     * @return true=已执行复活
     */
    public boolean autoRebornHero(long heroObjGuid) {
        Hero hero = resolveHero(heroObjGuid);
        if (hero == null || !hero.isDead()) {
            return false;
        }

        int targetAngle = normalizeAngleDeg((int) Math.round(Math.toDegrees(gameUnitQueryService
            .getDirectionAngle(hero))));
        // 对齐 C++ AskRebornHero 的 ResetPos(pcHero, GetHeroBornPos(), TRUE)：复位到出生点。
        // 出生点以英雄入场时写入的为准（HeroRuntime 的 born 从未被赋值，不能作为唯一依据）。
        if (hero.isBornPosInitialized()) {
            gameObjectService.setPosition(hero,
                battleValueFactoryAccess.position(hero.getBornX(), hero.getBornY(), hero.getBornZ()));
            double radians = Math.toRadians(hero.getBornAngle());
            gameObjectService.setDirection(hero,
                battleValueFactoryAccess.vector3(Math.cos(radians), 0.0, Math.sin(radians)));
            targetAngle = normalizeAngleDeg((int) Math.round(hero.getBornAngle()));
        }

        // 对齐 C++ SendMsgToSelfAndOB：复活消息只发给英雄主人和OB观众
        notifyService.notifyHeroReborn(heroObjGuid);
        gameUnitTableDao.updateCurrentHealth(hero, hero.getMaxHealth());
        gameUnitTableDao.updateCurrentMana(hero, hero.getMaxMana());
        gameUnitQueryService.getCombatAccess(hero).revive(hero, 100);
        // 对齐 C++ AskRebornHero 的 FullHP/FullMP：revive 只回血，蓝量与血量上限需显式补满。
        gameUnitTableDao.updateCurrentHealth(hero, hero.getMaxHealth());
        gameUnitTableDao.updateCurrentMana(hero, hero.getMaxMana());

        int posX = (int) Math.round(hero.getPosX());
        int posZ = (int) Math.round(hero.getPosZ());
        capabilityBundle.updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
        capabilityBundle.notifyHeroInfoChanged(heroObjGuid);
        return true;
    }

    private void runBuyRebornHero(long userId, FreeStateSyncBridge freeStateSyncBridge) {
        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(heroObjGuid);
        if (hero == null || !hero.isDead()) {
            return;
        }

        int rebornCost = heroService.getBuyRebornCost(hero);
        if (!heroService.canBuyRebornWithCost(hero, rebornCost)) {
            return;
        }

        HeroRuntime heroRuntime = capabilityBundle.getHeroRuntime(heroObjGuid);
        int targetAngle = normalizeAngleDeg(
            (int) Math.round(Math.toDegrees(gameUnitQueryService.getDirectionAngle(hero))));
        if (heroRuntime != null) {
            gameObjectService.setPosition(hero,
                battleValueFactoryAccess.position(heroRuntime.getBornX(), hero.getPosY(), heroRuntime.getBornZ()));
            double radians = Math.toRadians(heroRuntime.getBornAngle());
            gameObjectService.setDirection(hero,
                battleValueFactoryAccess.vector3(Math.cos(radians), 0.0, Math.sin(radians)));
            targetAngle = normalizeAngleDeg(heroRuntime.getBornAngle());
        }

        // 对齐 C++ SendMsgToSelfAndOB：复活消息只发给英雄主人和OB观众
        notifyService.notifyHeroReborn(heroObjGuid);
        gameUnitQueryService.getCombatAccess(hero).revive(hero, 100);
        gameUnitQueryService.getBehaviorAccess(hero).applyBuyRebornSuccess(hero, rebornCost);

        int posX = (int) Math.round(hero.getPosX());
        int posZ = (int) Math.round(hero.getPosZ());
        capabilityBundle.updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
        capabilityBundle.notifyHeroInfoChanged(heroObjGuid);
        notifyService.notifyHeroRebornTimes(userId, hero, 0, true);
        if (freeStateSyncBridge != null) {
            freeStateSyncBridge.syncFreeState(heroObjGuid, hero);
        }
        // 对齐 C++ SendMsgToSelfAndOB：复活成功消息只发给英雄主人和OB观众
        notifyService.notifyBuyRebornSuccess(heroObjGuid);
    }

    private Hero resolveHero(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return null;
        }

        GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    private int normalizeAngleDeg(int angle) {
        int normalized = angle % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }

}

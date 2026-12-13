package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BuyRebornHeroAction;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.FreeStateSyncBridge;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * battle 复活应用服务：负责购买复活的 battle/session 定位、复活编排与通知发送。
 */
public class BattleRecoveryAppService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();

    private final HeroService heroService = new HeroService();

    private final GameObjectService gameObjectService = new GameObjectService();

    BattleCommandExecutor battleCommandExecutor;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleRecoveryAppService() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattleRecoveryAppService(BattleCommandExecutor battleCommandExecutor) {
        this.battleCommandExecutor = battleCommandExecutor;
    }

    public void buyRebornHero(long userId, FreeStateSyncBridge freeStateSyncBridge) {
        battleCommandExecutor.executeInBattle(userId,
            new BuyRebornHeroAction(this, userId, freeStateSyncBridge));
    }

    /**
     * 自动复活（对齐 C++ CSSHero::CheckDeadState 到 CSSBattle::AskRebornHero 的链路）。
     *
     * <p>与买活的区别：不校验金币与可购买次数、不扣费、不改购买档位、不发 BuyRebornSuccess。
     * 复活动作本身与买活一致（复位出生点与朝向、通知复活、满血、同步位置与状态）。</p>
     *
     * @param session      战斗会话
     * @param heroObjGuid  英雄 objGuid
     * @return true=已执行复活
     */
    public boolean autoRebornHero(BattleSession session, long heroObjGuid) {
        Hero hero = resolveHero(session, heroObjGuid);
        if (hero == null || !hero.isDead()) {
            return false;
        }

        int targetAngle = normalizeAngleDeg((int) Math.round(Math.toDegrees(gameUnitQueryService
            .getDirectionAngle(hero))));
        // 对齐 C++ AskRebornHero 的 ResetPos(pcHero, GetHeroBornPos(), TRUE)：复位到出生点。
        // 出生点以英雄入场时写入的为准（HeroRuntime 的 born 从未被赋值，不能作为唯一依据）。
        if (hero.isBornPosInitialized()) {
            gameObjectService.setPosition(hero, new Position(hero.getBornX(), hero.getBornY(), hero.getBornZ()));
            double radians = Math.toRadians(hero.getBornAngle());
            gameObjectService.setDirection(hero, new Vector3(Math.cos(radians), 0.0, Math.sin(radians)));
            targetAngle = normalizeAngleDeg((int) Math.round(hero.getBornAngle()));
        }

        // 对齐 C++ SendMsgToSelfAndOB：复活消息只发给英雄主人和OB观众
        session.notifyService().notifyHeroReborn(heroObjGuid);
        gameUnitTableDao.updateCurrentHealth(hero, hero.getMaxHealth());
        gameUnitTableDao.updateCurrentMana(hero, hero.getMaxMana());
        gameUnitQueryService.getCombatAccess(hero).revive(hero, 100);
        // 对齐 C++ AskRebornHero 的 FullHP/FullMP：revive 只回血，蓝量与血量上限需显式补满。
        gameUnitTableDao.updateCurrentHealth(hero, hero.getMaxHealth());
        gameUnitTableDao.updateCurrentMana(hero, hero.getMaxMana());

        int posX = (int) Math.round(hero.getPosX());
        int posZ = (int) Math.round(hero.getPosZ());
        session.getCapabilityBundle().updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
        session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
        return true;
    }

    public void runBuyRebornHero(BattleSession session, long userId, FreeStateSyncBridge freeStateSyncBridge) {
        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(session, heroObjGuid);
        if (hero == null || !hero.isDead()) {
            return;
        }

        int rebornCost = heroService.getBuyRebornCost(hero);
        if (!heroService.canBuyRebornWithCost(hero, rebornCost)) {
            return;
        }

        HeroRuntime heroRuntime = session.getCapabilityBundle().getHeroRuntime(heroObjGuid);
        int targetAngle = normalizeAngleDeg(
            (int) Math.round(Math.toDegrees(gameUnitQueryService.getDirectionAngle(hero))));
        if (heroRuntime != null) {
            gameObjectService.setPosition(hero,
                new Position(heroRuntime.getBornX(), hero.getPosY(), heroRuntime.getBornZ()));
            double radians = Math.toRadians(heroRuntime.getBornAngle());
            gameObjectService.setDirection(hero, new Vector3(Math.cos(radians), 0.0, Math.sin(radians)));
            targetAngle = normalizeAngleDeg(heroRuntime.getBornAngle());
        }

        // 对齐 C++ SendMsgToSelfAndOB：复活消息只发给英雄主人和OB观众
        session.notifyService().notifyHeroReborn(heroObjGuid);
        gameUnitQueryService.getCombatAccess(hero).revive(hero, 100);
        gameUnitQueryService.getBehaviorAccess(hero).applyBuyRebornSuccess(hero, rebornCost);

        int posX = (int) Math.round(hero.getPosX());
        int posZ = (int) Math.round(hero.getPosZ());
        session.getCapabilityBundle().updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
        session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
        session.notifyService().notifyHeroRebornTimes(userId, hero, 0, true);
        if (freeStateSyncBridge != null) {
            freeStateSyncBridge.syncFreeState(session, heroObjGuid, hero);
        }
        // 对齐 C++ SendMsgToSelfAndOB：复活成功消息只发给英雄主人和OB观众
        session.notifyService().notifyBuyRebornSuccess(heroObjGuid);
    }

    private Hero resolveHero(BattleSession session, long heroObjGuid) {
        if (session == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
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

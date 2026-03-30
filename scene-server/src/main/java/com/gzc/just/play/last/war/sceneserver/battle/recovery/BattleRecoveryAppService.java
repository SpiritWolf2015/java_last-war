package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

/**
 * battle 复活应用服务：负责购买复活的 battle/session 定位、复活编排与通知发送。
 */
@Service
public class BattleRecoveryAppService {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    public void buyRebornHero(long userId, FreeStateSyncBridge freeStateSyncBridge) {
        executeInBattle(userId, session -> {
            Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            Hero hero = resolveHero(session, heroObjGuid);
            if (hero == null || !hero.isDead()) {
                return;
            }

            int rebornCost = hero.getBuyRebornCost();
            if (!hero.canBuyRebornWithCost(rebornCost)) {
                return;
            }

            HeroRuntime heroRuntime = session.getHeroRuntime(heroObjGuid);
            int targetAngle = normalizeAngleDeg((int) Math.round(Math.toDegrees(hero.getDirectionAngle())));
            if (heroRuntime != null) {
                hero.setPosition(new Position(heroRuntime.getBornX(), hero.getPosY(), heroRuntime.getBornZ()));
                double radians = Math.toRadians(heroRuntime.getBornAngle());
                hero.setDirection(new Vector3(Math.cos(radians), 0.0, Math.sin(radians)));
                targetAngle = normalizeAngleDeg(heroRuntime.getBornAngle());
            }

            sendNotifyHeroReborn(userId);
            hero.revive(100);
            hero.applyBuyRebornSuccess(rebornCost);

            int posX = (int) Math.round(hero.getPosX());
            int posZ = (int) Math.round(hero.getPosZ());
            session.updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
            session.notifyHeroInfoChanged(heroObjGuid);
            session.notifyHeroRebornTimes(userId, hero, 0, true);
            if (freeStateSyncBridge != null) {
                freeStateSyncBridge.syncFreeState(session, heroObjGuid, hero);
            }
            sendBuyRebornSuccess(userId, heroObjGuid);
        });
    }

    private void executeInBattle(long userId, Consumer<BattleSession> action) {
        if (userId <= 0 || action == null) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        BattleSession session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        session.submitCommand(action::accept);
    }

    private Hero resolveHero(BattleSession session, long heroObjGuid) {
        if (session == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit unit = session.getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    private void sendNotifyHeroReborn(long userId) {
        GSToGC.NotifyHeroReborn msg = GSToGC.NotifyHeroReborn.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn)
                .build();
        enhancedBattleSessionManager.sendToUser(
                userId,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE,
                msg.toByteArray());
    }

    private void sendBuyRebornSuccess(long userId, long heroObjGuid) {
        GSToGC.RebornSuccess msg = GSToGC.RebornSuccess.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess)
                .setGuid(heroObjGuid)
                .build();
        enhancedBattleSessionManager.sendToUser(
                userId,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE,
                msg.toByteArray());
    }

    private static int normalizeAngleDeg(int angle) {
        int normalized = angle % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }

    @FunctionalInterface
    public interface FreeStateSyncBridge {
        void syncFreeState(BattleSession session, long objGuid, GameUnit unit);
    }
}

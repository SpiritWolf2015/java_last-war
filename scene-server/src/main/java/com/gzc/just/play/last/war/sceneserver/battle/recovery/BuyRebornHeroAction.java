package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;

/** BuyRebornHeroAction：battle 线程内执行 goods/recovery 业务。 */
public class BuyRebornHeroAction implements Consumer<BattleSession> {

    private final BattleRecoveryAppService owner;

    private final long userId;

    private final FreeStateSyncBridge freeStateSyncBridge;

    public BuyRebornHeroAction(BattleRecoveryAppService owner, long userId, FreeStateSyncBridge freeStateSyncBridge) {
        this.owner = owner;
        this.userId = userId;
        this.freeStateSyncBridge = freeStateSyncBridge;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runBuyRebornHero(session, userId, freeStateSyncBridge);
    }
}

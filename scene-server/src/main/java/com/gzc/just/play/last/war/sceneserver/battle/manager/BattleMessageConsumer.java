package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Consumer;

/** 入站战斗消息消费者：委托 BattleSession 在 owner 线程内处理。 */
public class BattleMessageConsumer implements Consumer<BattleInbox.NetMessage> {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    public BattleMessageConsumer(BattleSession owner) {
        this.owner = owner;
    }

    @Override
    public void accept(BattleInbox.NetMessage message) {
        owner.processBattleMessage(message);
    }
}

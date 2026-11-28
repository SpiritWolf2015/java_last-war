package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskAutoAttack：skillId=0 表示普攻，按单位配置表解析普攻技能。 */
public final class AskAutoAttackMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleCombatMessageService service;

    @Inject
    public AskAutoAttackMessageHandler(BattleCombatMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handlePlayerAttack(playerId, 0L, 0);
    }
}

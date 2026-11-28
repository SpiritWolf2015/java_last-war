package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskUseSkill：解析 skillId 并委托攻击。 */
public final class AskUseSkillMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleCombatMessageService service;

    @Inject
    public AskUseSkillMessageHandler(BattleCombatMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(messageBytes);
        service.handlePlayerAttack(playerId, 0L, msg.getSkillid());
    }
}

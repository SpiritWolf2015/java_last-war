package com.gzc.just.play.last.war.sceneserver.battle.entry;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;

/**
 * 入场类入站消息编排服务（service 层）。
 *
 * <p>承接进入战斗请求的入口层委托，结果由 {@link EnterBattleResult} 封装。
 * 本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，不持有跨战斗状态，
 * 不提供全局反查入口。
 */
@BattleScope
public class BattleEntryMessageService implements InBattleService {

    /** 进战子域服务。 */
    private final BattleEntryAppService battleEntryAppService;

    /** 战斗命令入口窄接口：提供本场重连快照下发能力。 */
    private final BattleCommandAccess commandAccess;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleEntryAppService 进战子域服务
     * @param commandAccess 战斗命令入口窄接口
     */
    @Inject
    public BattleEntryMessageService(BattleEntryAppService battleEntryAppService,
        BattleCommandAccess commandAccess) {
        this.battleEntryAppService = battleEntryAppService;
        this.commandAccess = commandAccess;
    }

    /**
     * 处理玩家进入战斗请求（GCToSS.AskEnterBattle）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskEnterBattle -> CSSBattle::PostMsgToGC_EnterBattleState
     */
    public EnterBattleResult handleAskEnterBattle(Long userId,
        Long battleId,
        String nickname,
        Long characterId,
        Long clientTimeMillis) {
        return battleEntryAppService.enterBattle(userId, battleId, nickname, characterId,
            clientTimeMillis, commandAccess);
    }
}

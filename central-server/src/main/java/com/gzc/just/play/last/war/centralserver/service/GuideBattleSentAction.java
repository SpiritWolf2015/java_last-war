package com.gzc.just.play.last.war.centralserver.service;

import java.util.Map;
import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.centralserver.user.model.User;

/** 引导战 CreateBattle 下发结果的具名动作，仅在 central 全局 actor 内执行。 */
public class GuideBattleSentAction implements Consumer<Boolean> {

    private final GuideBattleCreationService service;

    private final long battleId;

    private final int mapId;

    private final long userId;

    private final int nsid;

    private final ChannelHandlerContext gateCtx;

    private final BattleType userBattleType;

    private final Integer ssid;

    private final UserBattleInfo battleInfo;

    private final User user;

    private final Map<Integer, Integer> aiRobots;

    private final Map<Integer, AiRobotIdentity> aiIdentities;

    /**
     * @param service 引导战服务
     * @param battleId 战斗 ID
     * @param mapId 地图 ID
     * @param userId 玩家 ID
     * @param nsid Gate 连接 ID
     * @param gateCtx Gate 连接上下文
     * @param userBattleType 玩家战斗类型
     * @param ssid 承载实例 ID
     * @param battleInfo 玩家战斗信息
     * @param user 玩家信息
     * @param aiRobots AI 补位表
     * @param aiIdentities AI 身份表
     */
    public GuideBattleSentAction(GuideBattleCreationService service, long battleId, int mapId, long userId,
        int nsid, ChannelHandlerContext gateCtx, BattleType userBattleType, Integer ssid,
        UserBattleInfo battleInfo, User user, Map<Integer, Integer> aiRobots,
        Map<Integer, AiRobotIdentity> aiIdentities) {
        this.service = service;
        this.battleId = battleId;
        this.mapId = mapId;
        this.userId = userId;
        this.nsid = nsid;
        this.gateCtx = gateCtx;
        this.userBattleType = userBattleType;
        this.ssid = ssid;
        this.battleInfo = battleInfo;
        this.user = user;
        this.aiRobots = aiRobots;
        this.aiIdentities = aiIdentities;
    }

    @Override
    public void accept(Boolean sent) {
        service.onGuideBattleSent(Boolean.TRUE.equals(sent), battleId, mapId, userId, nsid, gateCtx,
            userBattleType, ssid, battleInfo, user, aiRobots, aiIdentities);
    }
}

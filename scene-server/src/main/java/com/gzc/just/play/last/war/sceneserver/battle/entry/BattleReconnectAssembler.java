package com.gzc.just.play.last.war.sceneserver.battle.entry;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;

/**
 * EnterBattle / 重连协议组装器：统一收口 HeroList、BattleStateChange、NotifyReconnectInfo 的构建，
 * 避免 handler 持有状态映射与 protobuf 拼包细节。
 */
public class BattleReconnectAssembler {

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    /** 由显式工厂构造注入战斗信息能力。 */
    public BattleReconnectAssembler(BattleInfoAccess battleInfoAccess, BattleUserInfoAccess battleUserInfoAccess) {
        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;
    }

            /**
     * 进入战斗时下发给该玩家的可选英雄（对齐 C++：选人阶段客户端需要拿到可选列表）。
     *
     * 首选 CreateBattle 下发的可选英雄（canUseHeroList）；没有下发时回退为
     * 各座位已选英雄（旧行为，避免未下发配置时列表为空）。
     */
    public GSToGC.HeroList buildHeroList(BattleInfo battle, long timeDiff, BattleUserInfo currentUserInfo) {
        GSToGC.HeroList.Builder builder = GSToGC.HeroList.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList)
            .setTimeDiff(Math.max(0L, timeDiff));

        if (currentUserInfo != null && !currentUserInfo.getCanUseHeroList().isEmpty()) {
            for (int heroId : currentUserInfo.getCanUseHeroList()) {
                builder.addHeroid(heroId);
            }
            return builder.build();
        }

        if (battle == null || battle.getPlayerInfos() == null) {
            return builder.build();
        }

        for (BattleUserInfo userInfo : battle.getPlayerInfos().values()) {
            int heroId = userInfo != null && userInfo.getCharacterTypeId() != null
                ? userInfo.getCharacterTypeId()
                : 0;
            builder.addHeroid(heroId);
        }
        return builder.build();
    }

    /** 兼容旧签名：无当前玩家信息时按已选英雄下发 */
    public GSToGC.HeroList buildHeroList(BattleInfo battle, long timeDiff) {
        return buildHeroList(battle, timeDiff, null);
    }

    public GSToGC.BattleStateChange buildBattleStateChange(BattleInfo battle) {
        return GSToGC.BattleStateChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
            .setState(mapBattleState(battle != null ? battleInfoAccess.getStatus(battle) : null))
            .setStatetimeleft(estimateStateTimeLeft(battle))
            .build();
    }

    public GSToGC.NotifyReconnectInfo buildReconnectInfo(BattleInfo battle, BattleUserInfo currentUserInfo) {
        GSToGC.NotifyReconnectInfo.Builder builder = GSToGC.NotifyReconnectInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo)
            .setBattlestate(mapBattleState(battle != null ? battleInfoAccess.getStatus(battle) : null))
            .setRemainTimes(estimateStateTimeLeft(battle))
            .setIfob(currentUserInfo != null
                && Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(currentUserInfo)));

        if (battle == null || battle.getPlayerInfos() == null) {
            return builder.build();
        }

        int fallbackSeat = 1;
        for (BattleUserInfo info : battle.getPlayerInfos().values()) {
            if (info == null || info.getUserId() <= 0) {
                continue;
            }
            int seat = info.getPosition() > 0 ? info.getPosition() : fallbackSeat;
            boolean heroSelected = battleUserInfoAccess.getHeroChoosed(info)
                || (battleInfoAccess.getStatus(battle) == BattleState.IN_PROGRESS
                    && info.getCharacterTypeId() != null
                    && info.getCharacterTypeId() > 0);
            builder.addReconnectinfo(GSToGC.NotifyReconnectInfo.ReconnectInfo.newBuilder()
                .setPos(seat)
                .setGuid(info.getUserId())
                .setNickname(info.getNickname() != null ? info.getNickname() : "")
                .setHeroid(info.getCharacterTypeId() != null ? Math.max(0, info.getCharacterTypeId()) : 0)
                .setIfselected(heroSelected)
                .build());
            fallbackSeat++;
        }

        return builder.build();
    }

    /**
     * BattleState -> 协议值。
     *
     * 收敛为 {@link BattleState#getCode()} 的唯一委托：仓库里曾同时存在两份映射（这里是 0..4，
     * BattleService 那边写死 4/3/5/7），其中一份是错的，客户端因此收不到可识别的阶段值。
     */
    public int mapBattleState(BattleState status) {
        return status != null ? status.getCode() : BattleState.SELECTING_HERO.getCode();
    }

    public int estimateStateTimeLeft(BattleInfo battle) {
        if (battle == null || battleInfoAccess.getStatus(battle) == null) {
            return 0;
        }
        long now = System.currentTimeMillis();
        var switchKey = battleInfoAccess.getStatus(battle);
        if (switchKey == BattleState.SELECTING_HERO) {
            return calcTimeLeft(battle.getSelectHeroDeadline(), now);
        } else if (switchKey == BattleState.SELECTING_RUNE) {
            return calcTimeLeft(battle.getSelectRuneDeadline(), now);
        } else if (switchKey == BattleState.LOADING) {
            return calcTimeLeft(battle.getLoadingDeadline(), now);
        }
        return 0;
    }

    private int calcTimeLeft(Long deadline, long now) {
        if (deadline == null) {
            return 0;
        }
        long left = deadline - now;
        return (int) Math.max(0, left / 1000);
    }
}

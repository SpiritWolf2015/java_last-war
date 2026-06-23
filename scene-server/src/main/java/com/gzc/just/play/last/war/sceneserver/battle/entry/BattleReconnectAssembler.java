package com.gzc.just.play.last.war.sceneserver.battle.entry;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import org.springframework.stereotype.Component;

/**
 * EnterBattle / 重连协议组装器：统一收口 HeroList、BattleStateChange、NotifyReconnectInfo 的构建，
 * 避免 handler 持有状态映射与 protobuf 拼包细节。
 */
@Component
public class BattleReconnectAssembler {

    public GSToGC.HeroList buildHeroList(BattleInfo battle, long timeDiff) {
        GSToGC.HeroList.Builder builder = GSToGC.HeroList.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList)
                .setTimeDiff(Math.max(0L, timeDiff));

        if (battle == null || battle.getBattleUsers() == null) {
            return builder.build();
        }

        for (BattleUserInfo userInfo : battle.getBattleUsers().values()) {
            int heroId = userInfo != null && userInfo.getCharacterTypeId() != null
                    ? userInfo.getCharacterTypeId()
                    : 0;
            builder.addHeroid(heroId);
        }
        return builder.build();
    }

    public GSToGC.BattleStateChange buildBattleStateChange(BattleInfo battle) {
        return GSToGC.BattleStateChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
                .setState(mapBattleState(battle != null ? battle.getStatus() : null))
                .setStatetimeleft(estimateStateTimeLeft(battle))
                .build();
    }

    public GSToGC.NotifyReconnectInfo buildReconnectInfo(BattleInfo battle, BattleUserInfo currentUserInfo) {
        GSToGC.NotifyReconnectInfo.Builder builder = GSToGC.NotifyReconnectInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo)
                .setBattlestate(mapBattleState(battle != null ? battle.getStatus() : null))
                .setRemainTimes(estimateStateTimeLeft(battle))
                .setIfob(currentUserInfo != null && Boolean.TRUE.equals(currentUserInfo.getIsObserver()));

        if (battle == null || battle.getBattleUsers() == null) {
            return builder.build();
        }

        int fallbackSeat = 1;
        for (BattleUserInfo info : battle.getBattleUsers().values()) {
            if (info == null || info.getUserId() <= 0) {
                continue;
            }
            int seat = info.getPosition() > 0 ? info.getPosition() : fallbackSeat;
            boolean heroSelected = info.getHeroChoosed()
                    || (battle.getStatus() == BattleState.IN_PROGRESS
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

    public int mapBattleState(BattleState status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case SELECTING_HERO -> 0;
            case SELECTING_RUNE -> 1;
            case LOADING -> 2;
            case IN_PROGRESS -> 3;
            case FINISHED -> 4;
        };
    }

    public int estimateStateTimeLeft(BattleInfo battle) {
        if (battle == null || battle.getStatus() == null) {
            return 0;
        }
        long now = System.currentTimeMillis();
        return switch (battle.getStatus()) {
            case SELECTING_HERO -> calcTimeLeft(battle.getSelectHeroDeadline(), now);
            case SELECTING_RUNE -> calcTimeLeft(battle.getSelectRuneDeadline(), now);
            case LOADING -> calcTimeLeft(battle.getLoadingDeadline(), now);
            default -> 0;
        };
    }

    private int calcTimeLeft(Long deadline, long now) {
        if (deadline == null) {
            return 0;
        }
        long left = deadline - now;
        return (int) Math.max(0, left / 1000);
    }
}

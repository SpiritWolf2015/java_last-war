package com.gzc.just.play.last.war.sceneserver.battle.entry;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * EnterBattle / 重连协议组装器：统一收口 HeroList、BattleStateChange、NotifyReconnectInfo 的构建，
 * 避免 handler 持有状态映射与 protobuf 拼包细节。
 */
@Component
public class BattleReconnectAssembler implements InBattleService {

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

    /** 兼容旧签名：无当前玩家信息时按已选英雄下发 */
    public GSToGC.HeroList buildHeroList(BattleInfo battle, long timeDiff) {
        return buildHeroList(battle, timeDiff, null);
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

package com.gzc.just.play.last.war.centralserver.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家战斗信息（移植 C++ `CCSUserBattleInfo`，`CentralServer/CSBattleMgr/CSUser.h:36-80`）。
 *
 * 原件是 `CCSUser` 的成员 `m_sUserBattleInfoEx`，随用户对象生命周期存在，不落库。
 * C++ 里的 `Assert(type != eBattleType_Free)` 在此改为抛 {@link IllegalStateException}：
 * 用 Free 调用 {@link #changeTypeWithState(BattleType, BattleState)} 是明确的使用错误，
 * 应当在测试与联调期立即暴露而不是静默改写状态。
 */
public class UserBattleInfo {

    private static final Logger logger = LoggerFactory.getLogger(UserBattleInfo.class);

    private BattleType type = BattleType.Free;
    private BattleState state = BattleState.Free;
    /** 对应 C++ `UINT64 mBattleId` */
    private long battleId = 0L;
    /** 对应 C++ `UINT32 mBattleGrpId` */
    private long battleGrpId = 0L;

    public BattleType getBattleType() {
        return type;
    }

    public BattleState getBattleState() {
        return state;
    }

    public long getBattleId() {
        return battleId;
    }

    public long getBattleGrpId() {
        return battleGrpId;
    }

    /**
     * 清除战斗状态并记录原因码（移植 `Clear(int reason)`）。
     *
     * 原因码沿用 C++ 取值：11 队员退出、22 队长解散、33 队伍作废，
     * 1/2/3/5/6 留给后续战斗生命周期（`CSBattle` / `CSBattleMgr` 侧）。
     */
    public void clear(int reason) {
        this.type = BattleType.Free;
        this.state = BattleState.Free;
        this.battleId = 0L;
        this.battleGrpId = 0L;
        logger.info("[UserBattleInfo] clear by reason={}", reason);
    }

    /** 移植 `ChangeTypeWithState(type, state = eBattleState_Free)` */
    public void changeTypeWithState(BattleType type) {
        changeTypeWithState(type, BattleState.Free);
    }

    /** 移植 `ChangeTypeWithState(type, state)` */
    public void changeTypeWithState(BattleType type, BattleState state) {
        if (type == BattleType.Free) {
            throw new IllegalStateException(
                    "changeTypeWithState requires a non-Free BattleType (C++ Assert(type != eBattleType_Free))");
        }
        this.type = type;
        changeState(state);
    }

    /** 移植 `ChangeState(state)` */
    public void changeState(BattleState state) {
        this.state = state;
    }

    /** 移植 `ChangeBattleID(battleid)` */
    public void changeBattleId(long battleId) {
        this.battleId = battleId;
    }

    /** 移植 `ChangeBattleGrp(grpId)` */
    public void changeBattleGrp(long battleGrpId) {
        this.battleGrpId = battleGrpId;
    }
}

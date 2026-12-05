package com.gzc.just.play.last.war.centralserver.match.list;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig;
import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 普通对战匹配房间。
 *
 * 移植 C++ `CCSMatchRoom_Nomal`（`BattleMatcher/CMatchList_Nomal.h` 与
 * `src/CMatchList_Nomal.cpp`）：按阵营分组容纳队伍，随时间阶梯放宽「必定人数」
 * （`mMustCount`），到点或满员时用 AI 补足并开局。
 */
public class MatchRoomNomal {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchRoomNomal.class);

    /** 与 `MatchListVsAI` 一致：对齐 C++ `GSToGC.proto` 的 `NotifyBattleMatherCount`（130） */
    private static final int BATTLE_MATCHER_COUNT_MSG_ID =
        GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount_VALUE;

    private static final AtomicInteger ROOM_ID_SEQ = new AtomicInteger(0);

    private final SMapLogicCfg mapLogicCfg;

    private final int roomId;

    private final Map<Integer, List<MatchTeam>> teamMap = new LinkedHashMap<>();

    private final long[] checkTime = new long[ERoomTime.Total.ordinal()];

    private final int[] mustCount = new int[ERoomTime.Total.ordinal()];

    private final LongSupplier clock;

    private final Random random;

    /** Finish 档（必定用 AI 补足开局）的等待区间，缺省沿用 C++ 原件的 10/30 秒 */
    private final int aiFillWaitMinSeconds;

    private final int aiFillWaitMaxSeconds;

    private ERoomTime curRoomTime;

    private int userCount;

    private boolean invalid;

    private BattleMatchedHandler matchedHandler;

    public MatchRoomNomal(SMapLogicCfg mapLogicCfg) {
        this(mapLogicCfg, MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS, MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS);
    }

    public MatchRoomNomal(SMapLogicCfg mapLogicCfg, int aiFillWaitMinSeconds, int aiFillWaitMaxSeconds) {
        this(mapLogicCfg, System.currentTimeMillis() / 1000, new Random(),
            new SystemSecondsClock(), aiFillWaitMinSeconds, aiFillWaitMaxSeconds);
    }

    /** 测试用构造器：可注入当前时间（秒）与随机源 */
    MatchRoomNomal(SMapLogicCfg mapLogicCfg, long nowSeconds, Random random) {
        this(mapLogicCfg, nowSeconds, random, new SystemSecondsClock(),
            MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS, MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS);
    }

    MatchRoomNomal(SMapLogicCfg mapLogicCfg, long nowSeconds, Random random, LongSupplier clock) {
        this(mapLogicCfg, nowSeconds, random, clock,
            MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS, MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS);
    }

    MatchRoomNomal(SMapLogicCfg mapLogicCfg, long nowSeconds, Random random, LongSupplier clock,
        int aiFillWaitMinSeconds, int aiFillWaitMaxSeconds) {
        if (mapLogicCfg == null || mapLogicCfg.getPlayerModel().isEmpty()) {
            throw new IllegalArgumentException("MapLogicCfg with PlayerModel is required");
        }
        this.mapLogicCfg = mapLogicCfg;
        this.roomId = ROOM_ID_SEQ.incrementAndGet();
        this.random = random;
        this.clock = clock;
        this.aiFillWaitMinSeconds = aiFillWaitMinSeconds;
        this.aiFillWaitMaxSeconds = aiFillWaitMaxSeconds;
        this.userCount = 0;
        this.invalid = false;
        initTimeLadder(nowSeconds);
    }

    /**
     * 移植 `CCSMatchRoom_Nomal` 构造函数中的时间阶梯：从 Finish 往 Random1 逐级回退随机时间点，
     * 每级对应一个「必定人数」（机器人补足目标）。
     */
    private void initTimeLadder(long nowSeconds) {
        int perCount = (mapLogicCfg.getSeatCount() - 1) / (ERoomTime.Total.ordinal() - 1);

        curRoomTime = ERoomTime.Start;
        checkTime[ERoomTime.Start.ordinal()] = nowSeconds;
        mustCount[ERoomTime.Start.ordinal()] = 1 + perCount * 0;

        // C++ 原件为 RandInt(10,30)；改为可配置，缺省仍是 10/30
        int rand = randInt(aiFillWaitMinSeconds, aiFillWaitMaxSeconds);
        checkTime[ERoomTime.Finish.ordinal()] = nowSeconds + rand;
        mustCount[ERoomTime.Finish.ordinal()] = mapLogicCfg.getSeatCount();

        rand = nextRand(rand);
        checkTime[ERoomTime.Random4.ordinal()] = nowSeconds + rand;
        mustCount[ERoomTime.Random4.ordinal()] = 1 + perCount * 4;

        rand = nextRand(rand);
        checkTime[ERoomTime.Random3.ordinal()] = nowSeconds + rand;
        mustCount[ERoomTime.Random3.ordinal()] = 1 + perCount * 3;

        rand = nextRand(rand);
        checkTime[ERoomTime.Random2.ordinal()] = nowSeconds + rand;
        mustCount[ERoomTime.Random2.ordinal()] = 1 + perCount * 2;

        rand = nextRand(rand);
        checkTime[ERoomTime.Random1.ordinal()] = nowSeconds + rand;
        mustCount[ERoomTime.Random1.ordinal()] = 1 + perCount * 1;

        LOGGER.debug(
            "[MatchRoomNomal] roomId={} seatCount={} perCount={} ladder Start={} R1={} R2={} R3={} R4={} Finish={}",
            roomId, mapLogicCfg.getSeatCount(), perCount,
            mustCount[ERoomTime.Start.ordinal()], mustCount[ERoomTime.Random1.ordinal()],
            mustCount[ERoomTime.Random2.ordinal()], mustCount[ERoomTime.Random3.ordinal()],
            mustCount[ERoomTime.Random4.ordinal()], mustCount[ERoomTime.Finish.ordinal()]);
    }

    private int nextRand(int rand) {
        return rand > 0 ? randInt(rand / 2, rand - 1) : rand;
    }

    /** 移植 C++ `RandInt(Low, Up)` */
    private int randInt(int low, int up) {
        return (int) (random.nextDouble() * (up - low + 1)) + low;
    }

    public void setMatchedHandler(BattleMatchedHandler matchedHandler) {
        this.matchedHandler = matchedHandler;
    }

    public int getRoomId() {
        return roomId;
    }

    public int getUserCount() {
        return userCount;
    }

    public boolean isInvalid() {
        return invalid;
    }

    public Map<Integer, List<MatchTeam>> getTeamMap() {
        return teamMap;
    }

    /** 移植 `CCSMatchRoom_Nomal::AddOneTeam`：按阵营找能放下的位置 */
    public boolean addOneTeam(MatchTeam team) {
        if (invalid) {
            return false;
        }
        for (int i = 1; i <= mapLogicCfg.getPlayerModel().size(); i++) {
            int curTeamSize = teamSizeOfCamp(i);
            if (curTeamSize + team.getPlayerCount() <= mapLogicCfg.getPlayerModel().get(i - 1)) {
                List<MatchTeam> teamList = teamMap.get(i);
                if (teamList == null) {
                    teamList = new ArrayList<>();
                    teamMap.put(i, teamList);
                }
                teamList.add(team);
                userCount += team.getPlayerCount();
                team.switchMatch(true);
                postMatcherCount();
                return true;
            }
        }
        return false;
    }

    /** 移植 `CCSMatchRoom_Nomal::RemoveOneTeam` */
    public boolean removeOneTeam(MatchTeam team) {
        for (int i = 1; i <= mapLogicCfg.getPlayerModel().size(); i++) {
            List<MatchTeam> teams = teamMap.get(i);
            if (teams == null) {
                continue;
            }
            for (int k = 0; k < teams.size(); k++) {
                if (teams.get(k) == team) {
                    teams.remove(k);
                    userCount -= team.getPlayerCount();
                    if (userCount == 0) {
                        invalid = true;
                    }
                    team.switchMatch(false);
                    postMatcherCount();
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 移植 `CCSMatchRoom_Nomal::Update`。
     *
     * @return true 表示房间已结束（可销毁），与 C++ 语义一致
     */
    public boolean update() {
        if (userCount == 0 || invalid) {
            return true;
        }
        if (userCount == mapLogicCfg.getSeatCount()
            || mustCount[curRoomTime.ordinal()] == mapLogicCfg.getSeatCount()) {
            Map<Integer, Integer> aiRobots = buildAiRobots();
            // 与 C++ 一致：teamMap 是引用传递，回调返回后本房间会被销毁，实现须在回调内同步使用
            if (matchedHandler != null) {
                matchedHandler.onBattleMatched(EBattleMatchType.Nomal, mapLogicCfg.getMapId(), teamMap, aiRobots);
            } else {
                LOGGER.warn("[MatchRoomNomal] matched but no handler registered, roomId={}", roomId);
            }
            return true;
        }

        long curTime = clock.getAsLong();
        for (int i = curRoomTime.ordinal() + 1; i <= ERoomTime.Finish.ordinal(); i++) {
            if (curTime > checkTime[i]) {
                curRoomTime = ERoomTime.values()[i];
                postMatcherCount();
                break;
            }
        }
        return false;
    }

    /**
     * 构造 AI 补位表（移植 `Update`）：对每个阵营补足到 `PlayerModel[i-1]`，
     * 座位号 = `i + curTeamSize * PlayerModel.size()`。
     */
    private Map<Integer, Integer> buildAiRobots() {
        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        int modelSize = mapLogicCfg.getPlayerModel().size();
        for (int i = 1; i <= modelSize; i++) {
            int curTeamSize = teamSizeOfCamp(i);
            while (curTeamSize < mapLogicCfg.getPlayerModel().get(i - 1)) {
                aiRobots.put(i + curTeamSize * modelSize, i);
                curTeamSize++;
            }
        }
        return aiRobots;
    }

    private int teamSizeOfCamp(int camp) {
        List<MatchTeam> teams = teamMap.get(camp);
        int total = 0;
        if (teams != null) {
            for (MatchTeam t : teams) {
                total += t.getPlayerCount();
            }
        }
        return total;
    }

    /** 移植 `PostMsgToAll`：count 取 `max(userCount, mustCount[curRoomTime])` */
    private void postMatcherCount() {
        int count = Math.max(userCount, mustCount[curRoomTime.ordinal()]);
        GSToGC.BattleMatcherCount msg = GSToGC.BattleMatcherCount.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount)
            .setCount(count)
            .setMaxcount(mapLogicCfg.getSeatCount())
            .build();
        byte[] payload = msg.toByteArray();
        for (List<MatchTeam> teams : teamMap.values()) {
            for (MatchTeam team : teams) {
                for (MatchPlayer player : team.getPlayers()) {
                    player.postMsgToGc(BATTLE_MATCHER_COUNT_MSG_ID, payload);
                }
            }
        }
    }
}

package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.AiHeroSelectState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;

/**
 * AI 选英雄阶段驱动（对齐 C++ CSSBattle::CheckSelectHeroTimeout，SSBattle.cpp:206-285）。
 *
 * <p>由 BattleService.advanceBattlePhase 的选英雄阶段每 100ms 心跳驱动：为每个 AI 座位生成
 * 随机选英雄时间点，到点后先广播 TryToChooseHero（试选），达到次数阈值或阶段超时后广播
 * HeroInfo（最终选定）。状态随 BattleInfo 走，SHALL NOT 持有跨战斗全局表；复用 BattleService
 * 既有的 deadline 与 selectHero 全选推进，SHALL NOT 另起一套阶段时钟。
 */
public class AiHeroSelectTickSystem {

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

            private static final Logger LOGGER = LoggerFactory.getLogger(AiHeroSelectTickSystem.class);

    private final BattleService battleService;

    private final UnitConfigManager unitConfig;

    public AiHeroSelectTickSystem(BattleService battleService, UnitConfigManager unitConfig,
        BattleInfoAccess battleInfoAccess, BattleUserInfoAccess battleUserInfoAccess) {
        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;

        this.battleService = battleService;
        this.unitConfig = unitConfig;
    }

    /** 由 owner 线程在选英雄阶段的 100ms 心跳节拍调用。 */
    public void tick(BattleInfo battle, long nowMillis, BattlePhaseContextAccess context) {
        if (battle == null || battleInfoAccess.getStatus(battle) != BattleState.SELECTING_HERO) {
            return;
        }
        Long deadline = battle.getSelectHeroDeadline();
        boolean timeout = deadline != null && nowMillis >= deadline;
        List<Integer> pool = unitConfig != null ? unitConfig.getRobotChooseHeroList() : null;
        Random random = battle.getAiHeroSelectRandom();
        Map<Long, AiHeroSelectState> states = battle.getAiHeroSelectStates();

        for (BattleUserInfo user : battle.getPlayerInfos().values()) {
            if (user == null || !Boolean.TRUE.equals(battleUserInfoAccess.getIsAI(user))) {
                continue;
            }
            if (Boolean.TRUE.equals(battleUserInfoAccess.getHeroChoosed(user))) {
                continue;
            }
            long guid = user.getUserId();
            AiHeroSelectState state = states.get(guid);
            if (state == null) {
                // 对齐 C++：首轮只生成随机时间点，不立即选英雄
                int randomNum = AiHeroSelectConsts.RANDOM_MIN + random.nextInt(AiHeroSelectConsts.RANDOM_RANGE);
                state = new AiHeroSelectState();
                state.setNextSelectTimeMillis(nowMillis + randomNum % AiHeroSelectConsts.FIRST_DELAY_BOUND);
                states.put(guid, state);
                continue;
            }
            if (!timeout && nowMillis < state.getNextSelectTimeMillis()) {
                continue;
            }
            int heroId = pickHero(battle, pool, random);
            long nextTime = state.getNextSelectTimeMillis();
            if (timeout || state.getChooseTimes() >= nextTime % AiHeroSelectConsts.CHOOSE_TIMES_DIVISOR) {
                battleService.selectHero(guid, heroId);
            } else {
                state.setChooseTimes(state.getChooseTimes() + 1);
                battleService.trySelectHero(guid, heroId, context);
                state.setNextSelectTimeMillis(nowMillis + AiHeroSelectConsts.RETRY_MIN_DELAY
                    + random.nextInt(AiHeroSelectConsts.RETRY_RANGE));
            }
        }
    }

    /** 对齐 C++ RandomPickHero：从机器人英雄池取未被占用的类型，池不足时回退默认英雄。 */
    private int pickHero(BattleInfo battle, List<Integer> pool, Random random) {
        // 对齐 C++ RandomPickHero：只排除已最终锁定的英雄，试选中的临时值不占坑。
        // 6 个座位最终互不相同由 BattleHeroTypeAssigner 在出场 bootstrap 时保证。
        Set<Integer> used = new HashSet<>();
        for (BattleUserInfo u : battle.getPlayerInfos().values()) {
            if (u != null && Boolean.TRUE.equals(battleUserInfoAccess.getHeroChoosed(u))
                && u.getCharacterTypeId() != null && u.getCharacterTypeId() > 0) {
                used.add(u.getCharacterTypeId());
            }
        }
        if (pool != null) {
            List<Integer> available = new ArrayList<>();
            for (Integer heroTypeId : pool) {
                if (heroTypeId != null && heroTypeId > 0 && !used.contains(heroTypeId)) {
                    available.add(heroTypeId);
                }
            }
            if (!available.isEmpty()) {
                return available.get(random.nextInt(available.size()));
            }
        }
        LOGGER.warn("[AI_HERO_SELECT] robot hero pool exhausted, use default hero {}",
            BattleEntryConsts.DEFAULT_HERO_TYPE_ID);
        return BattleEntryConsts.DEFAULT_HERO_TYPE_ID;
    }
}

package com.gzc.just.play.last.war.centralserver.service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import javax.inject.Inject;

import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgConsts;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * AI 补位身份分配：移植 C++ {@code CCSBattle::CCSBattle}（{@code CSBattle.cpp:60-100}）。
 *
 * <p>头像从 {@code GetHeroHeadMap()} 随机取（空表为 0），名字从
 * {@code GetAiRobotNameMap()} 随机取并在同一场战斗内去重最多 32 次，超限追加
 * {@code _座位号}，空表兜底 {@code "AI"}。进程级单实例由显式装配持有，随机源随实例。
 */
public class AiRobotIdentityService implements ProcessService {

    private final AiRobotIdentityFactoryDao aiRobotIdentityFactoryDao;

    private final AiRobotNameCfgManager cfgManager;

    private final Random random = new Random();

    @Inject
    public AiRobotIdentityService(AiRobotNameCfgManager cfgManager,
        AiRobotIdentityFactoryDao aiRobotIdentityFactoryDao) {
        this.cfgManager = cfgManager;
        this.aiRobotIdentityFactoryDao = aiRobotIdentityFactoryDao;
    }

    /**
     * 按座位号生成一场战斗内全部 AI 身份。
     *
     * @param aiRobots 座位号到阵营的映射，可为 null
     * @return 座位号到身份的有序映射（与入参顺序一致）
     */
    public Map<Integer, AiRobotIdentity> assign(Map<Integer, Integer> aiRobots) {
        Map<Integer, AiRobotIdentity> identities = new LinkedHashMap<>();
        if (aiRobots == null) {
            return identities;
        }
        List<String> names = cfgManager.getAiRobotNames();
        List<Integer> heads = cfgManager.getHeroHeadIds();
        Set<String> hadRandNames = new HashSet<>();
        for (Integer seat : aiRobots.keySet()) {
            int headId = randomHeadId(heads);
            String nickname = randomNickname(names, hadRandNames, seat);
            hadRandNames.add(nickname);
            identities.put(seat, aiRobotIdentityFactoryDao.create(nickname, headId));
        }
        return identities;
    }

    /** 对齐 C++ {@code headMap.empty() ? 0 : headMap[RandInt(0, size-1)]}。 */
    private int randomHeadId(List<Integer> heads) {
        if (heads.isEmpty()) {
            return 0;
        }
        return heads.get(random.nextInt(heads.size()));
    }

    /** 对齐 C++ 名字池随机、同场去重 32 次重试与 {@code _seat} 后缀兜底。 */
    private String randomNickname(List<String> names, Set<String> hadRandNames, int seat) {
        if (names.isEmpty()) {
            return AiRobotNameCfgConsts.AI_NAME_FALLBACK;
        }
        String nickname = names.get(random.nextInt(names.size()));
        int tryTimes = 0;
        while (hadRandNames.contains(nickname)
            && ++tryTimes < AiRobotNameCfgConsts.MAX_NAME_RETRY_TIMES) {
            nickname = names.get(random.nextInt(names.size()));
        }
        if (tryTimes >= AiRobotNameCfgConsts.MAX_NAME_RETRY_TIMES) {
            nickname = nickname + "_" + seat;
        }
        return nickname;
    }
}

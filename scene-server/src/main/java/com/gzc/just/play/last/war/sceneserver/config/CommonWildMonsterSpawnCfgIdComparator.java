package com.gzc.just.play.last.war.sceneserver.config;

import java.util.Comparator;

/** 按 CommonWildMonsterSpawnCfg.pointId() 升序比较配置记录。 */
public class CommonWildMonsterSpawnCfgIdComparator implements Comparator<CommonWildMonsterSpawnCfg> {

    @Override
    public int compare(CommonWildMonsterSpawnCfg a, CommonWildMonsterSpawnCfg b) {
        return Integer.compare(a.pointId(), b.pointId());
    }
}

package com.gzc.just.play.last.war.sceneserver.config;

import java.util.Comparator;

/** 按 AltarBornNpcCfg.altarId() 升序比较配置记录。 */
public class AltarBornNpcCfgIdComparator implements Comparator<AltarBornNpcCfg> {

    @Override
    public int compare(AltarBornNpcCfg a, AltarBornNpcCfg b) {
        return Integer.compare(a.altarId(), b.altarId());
    }
}

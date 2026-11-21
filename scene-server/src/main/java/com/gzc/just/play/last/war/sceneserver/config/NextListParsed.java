package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

/** NextListParsed（自 SkillConfigManager 拆分出的顶层类型）。 */
public class NextListParsed {
    final List<Integer> ids;

    final List<EffectConfig.NextEffectCfg> cfgs;

    NextListParsed(List<Integer> ids, List<EffectConfig.NextEffectCfg> cfgs) {
        this.ids = ids;
        this.cfgs = cfgs;
    }
}

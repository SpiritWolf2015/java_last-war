package com.gzc.just.play.last.war.sceneserver.config;

/** ParsedNpcCfg（自 UnitConfigManager 拆分出的顶层类型）。 */
public final class ParsedNpcCfg {
    final int npcTypeId;

    final UnitConfig unitCfg;

    ParsedNpcCfg(int npcTypeId, UnitConfig unitCfg) {
        this.npcTypeId = npcTypeId;
        this.unitCfg = unitCfg;
    }
}

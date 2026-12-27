package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 引导战结束奖励配置（移植 C++ {@code CCSCfgMgr::LoadGuideBattleEndAward} 与
 * {@code GetGuideAwardInfo}，
 * {@code CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:824-865/873-880}）。
 *
 * <p>启动期从 {@code CS_Award.xml} 按 {@code info.mapid} 载入一张普通 {@link Map}；
 * 未命中 mapId SHALL 返回全零配置（对齐 C++ out 参数语义），SHALL NOT 抛异常。</p>
 */
@Singleton
public class GuideAwardCfgManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideAwardCfgManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideAwardCfgManager.class);

    private final Map<Integer, GuideAwardCfg> guideAwardMap = new LinkedHashMap<>();

    /** 由启动壳显式调用，启动时读取一次配置。 */
    public void init() {
        guideAwardMap.clear();
        Element root = CfgXml.loadRoot(CsConfigConsts.GUIDE_AWARD_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int mapId = CfgXml.attrIntOf(info, "mapid", 0);
            if (mapId == 0) {
                continue;
            }
            GuideAwardCfg cfg = new GuideAwardCfg();
            cfg.setTaskId(CfgXml.intOf(info, "id", 0));
            cfg.setGold(CfgXml.intOf(info, "cp", 0));
            cfg.setDiamond(CfgXml.intOf(info, "rmb", 0));
            cfg.setHeroid(CfgXml.intOf(info, "hero", 0));
            cfg.setRuneid(CfgXml.intOf(info, "Rune", 0));
            cfg.setSkinid(CfgXml.intOf(info, "skin", 0));
            cfg.setExp(CfgXml.intOf(info, "exp", 0));
            guideAwardMap.put(mapId, cfg);
        }
        LOGGER.info("[GuideAwardCfgManager] loaded guide awards={}", guideAwardMap.size());
    }

    /**
     * 按地图 id 取引导奖励配置。
     *
     * @param mapId 地图 id
     * @return 奖励配置；未命中时为全零配置
     */
    public GuideAwardCfg getGuideAwardInfo(int mapId) {
        GuideAwardCfg cfg = guideAwardMap.get(mapId);
        return cfg == null ? new GuideAwardCfg() : cfg;
    }
}

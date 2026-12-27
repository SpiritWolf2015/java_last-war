package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 地图默认英雄配置（对齐 C++ {@code CSSCfgMgr::LoadSSGuideUserHeroCfg} / {@code GetUserHeroIdByMapId}）。
 *
 * <p>C++ 事实（行号实测）：
 * 配置源 {@code conf/CSBattleMgr/SSGuideCfg/SS_userHero.xml}，装载见
 * {@code SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:1019-1065}，容器为
 * {@code map<mapId, vector<INT32>>}（{@code SSCfgMgr.h:346}）；取用时只取首个元素
 * （{@code SSCfgMgrExt.cpp:1073-1080}），未配置返回 <b>0</b>。</p>
 *
 * <p>调用点 {@code SSBattle.cpp:339}：仅在<b>真实玩家未指定英雄</b>
 * （{@code un32HeroTypeID < 1}）时作为回退；机器人走 {@code RandomPickHero}，两者不同源——
 * 因此 19999 不在机器人英雄池区间内是<b>正常现象</b>，不是缺陷。</p>
 */
@Singleton
public class UserHeroConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserHeroConfigManager.class);

    private final Map<Integer, List<Integer>> userHeroByMap = new HashMap<>();

    @Inject
    public UserHeroConfigManager() {
        loadDefaults();
    }

    /**
     * 取指定地图的默认英雄类型 ID。
     *
     * @param mapId 地图 ID，可为 null
     * @return 配置的首个英雄类型 ID；未配置或 mapId 为空返回 0（对齐 C++ 返回 0）
     */
    public int getUserHeroIdByMapId(Integer mapId) {
        if (mapId == null || mapId <= 0) {
            return 0;
        }
        List<Integer> heroes = userHeroByMap.get(mapId);
        if (heroes == null || heroes.isEmpty()) {
            return 0;
        }
        return heroes.get(0);
    }

    /** 注册一个地图的默认英雄（供测试与后续扩展使用）。 */
    public void register(int mapId, int heroTypeId) {
        if (mapId <= 0 || heroTypeId <= 0) {
            return;
        }
        List<Integer> heroes = userHeroByMap.get(mapId);
        if (heroes == null) {
            List<Integer> created = new ArrayList<>();
            List<Integer> existing = userHeroByMap.putIfAbsent(mapId, created);
            heroes = existing != null ? existing : created;
        }
        heroes.add(heroTypeId);
    }

    private void loadDefaults() {
        if (!loadFromClasspathXml("guide/SS_userHero.xml")) {
            LOGGER.info("User hero config absent, GetUserHeroIdByMapId will return 0 (aligned with C++)");
        }
    }

    private boolean loadFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("User hero config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("mapid"));
                int heroTypeId = parseInt(childText(info, "id"));
                register(mapId, heroTypeId);
            }
            LOGGER.info("Loaded user hero config from {}: maps={}", path, userHeroByMap.size());
            return true;
        } catch (Exception e) {
            LOGGER.warn("Failed to load user hero config: {}", path, e);
            return false;
        }
    }

    private static String childText(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        return nodes.getLength() > 0 ? nodes.item(0).getTextContent() : "";
    }

    private static int parseInt(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

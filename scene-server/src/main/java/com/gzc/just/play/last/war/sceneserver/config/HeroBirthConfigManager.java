package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 英雄出生点配置（对齐 C++ {@code CSSCfgMgr::loadHeroBornCfg} + {@code getHeroBornCfg}）。
 *
 * 配置文件：{@code CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml}（与 C++ 同一份）。
 * C++ 侧解析见 {@code SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:15-80}：
 * 按 {@code MapID} 属性 + {@code Camp} 子节点索引，{@code HeroBirthCoordinates} 与
 * {@code Orientation} 都是 {@code "x,y,z"} 文本，分别落到 {@code SHeroBornPos.bPos} / {@code bPosDir}。
 *
 * 消费点：{@code BattleService#bootstrapBattleWorldIfNeeded} 用它给每个英雄算出生点与朝向。
 */
public class HeroBirthConfigManager {

    private static final Logger log = LoggerFactory.getLogger(HeroBirthConfigManager.class);
    private static final HeroBirthConfigManager INSTANCE = new HeroBirthConfigManager();

    private static final String RESOURCE = "CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml";

    /** C++ 里地图 id 缺省/兜底都围绕 mapId 1001 展开（SS_HeroBirthConfig.xml 的第一组）。 */
    private static final int DEFAULT_MAP_ID = 1001;
    private static final int DEFAULT_CAMP = 1;

    /** 与 C++ conf 中 mapId=1001 / camp=1 一致的最终兜底（只在资源缺失或解析失败时使用）。 */
    private static final HeroBornPos BUILTIN_FALLBACK =
            new HeroBornPos(DEFAULT_MAP_ID, DEFAULT_CAMP, new Vector3(7069, 5971, 10018), new Vector3(1, 0, 0));

    public static HeroBirthConfigManager getInstance() {
        return INSTANCE;
    }

    /**
     * 英雄出生点：{@code bPos} 为泉水坐标，{@code bPosDir} 为初始朝向。
     */
    public record HeroBornPos(int mapId, int camp, Vector3 pos, Vector3 dir) {
    }

    private final Map<Integer, Map<Integer, HeroBornPos>> byMapAndCamp = new LinkedHashMap<>();

    private HeroBirthConfigManager() {
        load();
    }

    /**
     * 取指定地图 / 阵营的出生点。
     *
     * 查不到时按「同阵营的 mapId 1001 → camp 1 → 内置兜底」逐级回退并告警，
     * SHALL NOT 静默返回零坐标——零坐标会让全部英雄叠在地图原点且难以察觉。
     */
    public HeroBornPos getHeroBornPos(int mapId, int camp) {
        Map<Integer, HeroBornPos> byCamp = byMapAndCamp.get(mapId);
        HeroBornPos exact = byCamp != null ? byCamp.get(camp) : null;
        if (exact != null) {
            return exact;
        }

        Map<Integer, HeroBornPos> defaultMap = byMapAndCamp.get(DEFAULT_MAP_ID);
        HeroBornPos fallback = defaultMap != null ? defaultMap.get(camp) : null;
        if (fallback == null && defaultMap != null) {
            fallback = defaultMap.get(DEFAULT_CAMP);
        }
        if (fallback == null) {
            fallback = BUILTIN_FALLBACK;
        }
        log.warn("[HeroBirthCfg] missing born pos for mapId={}, camp={}, fallback to mapId={}, camp={}",
                mapId, camp, fallback.mapId(), fallback.camp());
        return fallback;
    }

    private void load() {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                log.warn("[HeroBirthCfg] resource not found: {}", RESOURCE);
                return;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Element root = factory.newDocumentBuilder().parse(in).getDocumentElement();

            NodeList infos = root.getElementsByTagName("info");
            for (int i = 0; i < infos.getLength(); i++) {
                Element info = (Element) infos.item(i);
                int mapId = parseInt(info.getAttribute("MapID"), 0);
                int camp = parseInt(textOf(info, "Camp"), 0);
                Vector3 pos = parseVector3(textOf(info, "HeroBirthCoordinates"));
                Vector3 dir = parseVector3(textOf(info, "Orientation"));
                if (mapId <= 0 || camp <= 0 || pos == null || dir == null) {
                    log.warn("[HeroBirthCfg] skip invalid row: mapId={}, camp={}", mapId, camp);
                    continue;
                }
                byMapAndCamp.computeIfAbsent(mapId, k -> new LinkedHashMap<>())
                        .put(camp, new HeroBornPos(mapId, camp, pos, dir));
            }
            log.info("[HeroBirthCfg] loaded mapCount={} ({})", byMapAndCamp.size(), RESOURCE);
        } catch (Exception e) {
            log.error("[HeroBirthCfg] failed to load " + RESOURCE, e);
        }
    }

    private static String textOf(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        return nodes.item(0).getTextContent() == null ? null : nodes.item(0).getTextContent().trim();
    }

    private static Vector3 parseVector3(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length < 3) {
            return null;
        }
        return new Vector3(
                parseDouble(parts[0].trim()),
                parseDouble(parts[1].trim()),
                parseDouble(parts[2].trim())
        );
    }

    private static int parseInt(String text, int defaultValue) {
        if (text == null || text.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static double parseDouble(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}

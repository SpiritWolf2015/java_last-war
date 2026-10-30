package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 地图静态 NPC 配置管理器（对齐 C++ {@code SMapObjCfg}）。
 *
 * <p>C++ 结构（见 FBAll_Const.h:2122-2130）：
 * <pre>
 * struct SMapObjCfg{
 *     UINT32      un32MapID;      // 地图 ID
 *     EObjectType eObjTypeID;     // 对象类型（hero/soldier/monster/npc/building）
 *     UINT32      un32ObjIdx;     // 对象索引
 *     INT32       n32CampID;      // 阵营 ID
 *     CVector3D   cBornPos;       // 出生位置
 *     CVector3D   cBorDir;        // 出生方向
 *     INT32       n32Visibility;  // 可见范围
 *     EAttackMode eAttackMode;    // 攻击模式
 * };
 * </pre>
 *
 * <p>Java 对应记录 {@link MapStaticNpcCfg}，从 {@code map/SS_MapObjConfig.xml} 加载。
 */
@Component
public class MapObjConfigManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapObjConfigManager.class);

    /**
     * 静态 NPC 配置记录（对齐 C++ {@code SMapObjCfg}）。
     */
    public record MapStaticNpcCfg(
            int mapId,
            int objTypeId,       // 对齐 C++ eObjTypeID，即 unitTypeId
            int objIdx,          // 对齐 C++ un32ObjIdx
            int campId,          // 对齐 C++ n32CampID
            Position bornPos,    // 对齐 C++ cBornPos
            Vector3 bornDir,     // 对齐 C++ cBorDir
            int visibility,      // 对齐 C++ n32Visibility，默认 1000
            int attackMode       // 对齐 C++ eAttackMode
    ) {
    }

    /** 按 mapId 索引的静态 NPC 配置列表。 */
    private final Map<Integer, List<MapStaticNpcCfg>> cfgByMap = new ConcurrentHashMap<>();

    public MapObjConfigManager() {
        loadDefaults();
    }

    /**
     * 获取指定地图的所有静态 NPC 配置。
     *
     * @param mapId 地图 ID
     * @return 静态 NPC 配置列表，若没有配置则返回空列表
     */
    public List<MapStaticNpcCfg> getConfigs(int mapId) {
        if (mapId <= 0) {
            return Collections.emptyList();
        }
        List<MapStaticNpcCfg> list = cfgByMap.get(mapId);
        return list != null ? Collections.unmodifiableList(list) : Collections.emptyList();
    }

    /**
     * 根据 objIdx 获取指定地图的单个静态 NPC 配置。
     *
     * @param mapId  地图 ID
     * @param objIdx 对象索引
     * @return 匹配的配置，若未找到则返回 null
     */
    public MapStaticNpcCfg getConfig(int mapId, int objIdx) {
        List<MapStaticNpcCfg> cfgs = cfgByMap.get(mapId);
        if (cfgs == null) {
            return null;
        }
        for (MapStaticNpcCfg cfg : cfgs) {
            if (cfg.objIdx() == objIdx) {
                return cfg;
            }
        }
        return null;
    }

    /**
     * 运行时注册静态 NPC 配置（供测试或动态加载使用）。
     */
    public void register(int mapId, MapStaticNpcCfg cfg) {
        if (mapId <= 0 || cfg == null) {
            return;
        }
        cfgByMap.computeIfAbsent(mapId, k -> new ArrayList<>()).add(cfg);
    }

    // ------------------------------------------------------------------------
    // XML 加载
    // ------------------------------------------------------------------------

    private void loadDefaults() {
        boolean loaded = loadFromClasspathXml("map/SS_MapObjConfig.xml");
        if (!loaded) {
            LOGGER.info("MapObjConfig not found on classpath, static NPC loading will be skipped");
        }
    }

    @SuppressWarnings("java:S2755")
    private boolean loadFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.debug("MapObjConfig XML not found: {}", path);
                return false;
            }
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            doc.getDocumentElement().normalize();
            NodeList nodeList = doc.getElementsByTagName("info");

            // 静态 NPC 的 objGUID 直接取自 objIdx（对齐 C++ AddNPC），同一地图内 objIdx 必须唯一，
            // 否则后创建的会顶掉先创建的（C++ 对应行为是 AddNPC 查重失败）。
            Map<Integer, Set<Integer>> seenObjIdxByMap = new HashMap<>();

            for (int i = 0; i < nodeList.getLength(); i++) {
                Element elem = (Element) nodeList.item(i);
                MapStaticNpcCfg cfg = parseInfoElement(elem);
                if (cfg != null && cfg.mapId() > 0) {
                    if (!seenObjIdxByMap.computeIfAbsent(cfg.mapId(), k -> new HashSet<>()).add(cfg.objIdx())) {
                        LOGGER.error("Duplicate static NPC objIdx={} in mapId={} ({}), "
                                + "later one would overwrite the earlier unit", cfg.objIdx(), cfg.mapId(), path);
                        continue;
                    }
                    cfgByMap.computeIfAbsent(cfg.mapId(), k -> new ArrayList<>()).add(cfg);
                }
            }
            LOGGER.info("Loaded MapObjConfig: {} configs across {} maps", countTotal(), cfgByMap.size());
            return true;
        } catch (Exception e) {
            LOGGER.warn("Failed to load MapObjConfig from {}", path, e);
            return false;
        }
    }

    private int countTotal() {
        return cfgByMap.values().stream().mapToInt(List::size).sum();
    }

    private static MapStaticNpcCfg parseInfoElement(Element elem) {
        try {
            int mapId = parseIntAttr(elem, "MapID");
            if (mapId <= 0) {
                return null;
            }
            int objIdx = parseInt(getTagValue(elem, "ObjIdx"));
            int objTypeId = parseInt(getTagValue(elem, "ObjTypeId"));
            int campId = parseInt(getTagValue(elem, "CampId"));
            int visibility = parseInt(getTagValue(elem, "Visibility"));
            int attackMode = parseInt(getTagValue(elem, "AttackMode"));

            Position bornPos = parsePosition(getTagValue(elem, "BornCoordinates"));
            Vector3 bornDir = parseVector3(getTagValue(elem, "Orientation"));

            return new MapStaticNpcCfg(
                    mapId, objTypeId, objIdx, campId,
                    bornPos, bornDir,
                    Math.max(0, visibility) > 0 ? visibility : 1000,
                    attackMode
            );
        } catch (Exception e) {
            LOGGER.debug("Failed to parse MapObjConfig element", e);
            return null;
        }
    }

    // ---- XML 解析辅助 ----

    private static String getTagValue(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        if (list.getLength() == 0) {
            return "";
        }
        return list.item(0).getTextContent().trim();
    }

    private static int parseIntAttr(Element elem, String attrName) {
        String v = elem.getAttribute(attrName);
        return parseInt(v);
    }

    private static int parseInt(String s) {
        if (s == null || s.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Position parsePosition(String coords) {
        if (coords == null || coords.isBlank()) {
            return new Position(0, 0, 0);
        }
        String[] parts = coords.split(",");
        if (parts.length < 3) {
            return new Position(0, 0, 0);
        }
        return new Position(
                Integer.parseInt(parts[0].trim()),
                Integer.parseInt(parts[1].trim()),
                Integer.parseInt(parts[2].trim())
        );
    }

    private static Vector3 parseVector3(String dir) {
        if (dir == null || dir.isBlank()) {
            return new Vector3(1, 0, 0);
        }
        String[] parts = dir.split(",");
        if (parts.length < 3) {
            return new Vector3(1, 0, 0);
        }
        return new Vector3(
                Double.parseDouble(parts[0].trim()),
                Double.parseDouble(parts[1].trim()),
                Double.parseDouble(parts[2].trim())
        );
    }
}

package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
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
@Singleton
public final class MapObjConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapObjConfigManager.class);

    /** 构造期一次性装载的只读快照：按 mapId 索引的静态 NPC 配置列表。 */
    private final Map<Integer, List<MapStaticNpcCfg>> cfgByMap;

    @Inject
    public MapObjConfigManager() {
        Map<Integer, List<MapStaticNpcCfg>> loaded = new HashMap<>();
        loadDefaults(loaded);
        Map<Integer, List<MapStaticNpcCfg>> snapshot = new HashMap<>();
        for (Map.Entry<Integer, List<MapStaticNpcCfg>> entry : loaded.entrySet()) {
            snapshot.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.cfgByMap = Map.copyOf(snapshot);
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

    /** 构造期装载入口：只写构造期局部容器，发布后不可达。 */
    private void register(Map<Integer, List<MapStaticNpcCfg>> target, int mapId, MapStaticNpcCfg cfg) {
        if (mapId <= 0 || cfg == null) {
            return;
        }
        var list = target.get(mapId);
        if (list == null) {
            list = new ArrayList<>();
            target.put(mapId, list);
        }
        list.add(cfg);
    }

    // ------------------------------------------------------------------------
    // XML 加载
    // ------------------------------------------------------------------------

    private void loadDefaults(Map<Integer, List<MapStaticNpcCfg>> target) {
        boolean loaded = loadFromClasspathXml("map/SS_MapObjConfig.xml", target);
        if (!loaded) {
            LOGGER.info("MapObjConfig not found on classpath, static NPC loading will be skipped");
        }
    }

    @SuppressWarnings("java:S2755")
    private boolean loadFromClasspathXml(String path,
        Map<Integer, List<MapStaticNpcCfg>> target) {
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
                    var seen = seenObjIdxByMap.get(cfg.mapId());
                    if (seen == null) {
                        seen = new HashSet<>();
                        seenObjIdxByMap.put(cfg.mapId(), seen);
                    }
                    if (!seen.add(cfg.objIdx())) {
                        LOGGER.error("Duplicate static NPC objIdx={} in mapId={} ({}), "
                            + "later one would overwrite the earlier unit", cfg.objIdx(), cfg.mapId(), path);
                        continue;
                    }
                    var list = target.get(cfg.mapId());
                    if (list == null) {
                        list = new ArrayList<>();
                        target.put(cfg.mapId(), list);
                    }
                    list.add(cfg);
                }
            }
            LOGGER.info("Loaded MapObjConfig: {} configs across {} maps", countTotal(target), target.size());
            return true;
        } catch (Exception e) {
            LOGGER.warn("Failed to load MapObjConfig from {}", path, e);
            return false;
        }
    }

    private int countTotal(Map<Integer, List<MapStaticNpcCfg>> target) {
        int total = 0;
        for (var list : target.values()) {
            total += list.size();
        }
        return total;
    }

    private MapStaticNpcCfg parseInfoElement(Element elem) {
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
                attackMode);
        } catch (Exception e) {
            LOGGER.debug("Failed to parse MapObjConfig element", e);
            return null;
        }
    }

    // ---- XML 解析辅助 ----

    private String getTagValue(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        if (list.getLength() == 0) {
            return "";
        }
        return list.item(0).getTextContent().trim();
    }

    private int parseIntAttr(Element elem, String attrName) {
        String v = elem.getAttribute(attrName);
        return parseInt(v);
    }

    private int parseInt(String s) {
        if (s == null || s.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private Position parsePosition(String coords) {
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
            Integer.parseInt(parts[2].trim()));
    }

    private Vector3 parseVector3(String dir) {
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
            Double.parseDouble(parts[2].trim()));
    }
}

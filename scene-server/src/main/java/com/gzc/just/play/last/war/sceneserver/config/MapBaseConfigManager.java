package com.gzc.just.play.last.war.sceneserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基地与兵线路径映射配置（对齐 C++ {@code m_MapSolderBaseInfoCfg}）。
 *
 * <p>C++ 侧：
 * <ul>
 *   <li>结构 {@code std::map<mapid, std::map<pathid, SMapSolderInfoCfg>>}（{@code SSCfgMgr.h:305}）</li>
 *   <li>加载 {@code LoadSSMapSolderInfoCfg()}（{@code SSCfgMgrExt.cpp:199-318}），
 *       配置文件 {@code CSBattleMgr/MapConfig/SS_MapBaseConfig.xml}</li>
 *   <li>{@code baseBuildIdxCfg} 来自 {@code <BaseID>}，内层键 {@code pathId} 来自 {@code <WayID>}</li>
 *   <li>查询 {@code CheckObjIdIsBaseBuild(mapid, objidx, pathId)}（{@code SSCfgMgrExt.cpp:633-652}）：
 *       线性遍历 pathId 层，命中 {@code baseBuildIdxCfg == objidx} 则返回该 pathId</li>
 * </ul>
 *
 * <p>传入的 objidx 是静态建筑在 {@code MapObjCfg} 里的 {@code un32ObjIdx}
 * （C++ 里它同时就是建筑 objGUID，见 {@code SSBattle.cpp:1428-1432}）。
 * 同一 BaseID 会出现在多条 WayID 上（如 map1001 的 WayID 2 与 4 都是 BaseID=1），
 * 与 C++ 一致：按 pathId 升序取第一个命中。
 */
@Component
public class MapBaseConfigManager {

    private static final Logger log = LoggerFactory.getLogger(MapBaseConfigManager.class);

    private static final String RESOURCE = "CSBattleMgr/MapConfig/SS_MapBaseConfig.xml";

    /** mapId -> (pathId -> baseId)，按 pathId 升序（对齐 C++ 的 std::map 有序语义）。 */
    private final Map<Integer, TreeMap<Integer, Integer>> baseIdByPathByMap = new ConcurrentHashMap<>();

    public MapBaseConfigManager() {
        loadDefaults();
    }

    /**
     * 查询某个 objIdx 是否是本地图登记过的基地，命中则返回其 pathId。
     *
     * @param mapId  地图 ID
     * @param objIdx 静态建筑的对象索引（C++ {@code un32ObjIdx} / {@code baseBuildIdxCfg}）
     * @return pathId（>0 表示命中且可用）；0 表示未命中或该地图没有基地配置
     */
    public int findBasePathId(int mapId, long objIdx) {
        if (mapId <= 0 || objIdx <= 0) {
            return 0;
        }
        TreeMap<Integer, Integer> baseIdByPath = baseIdByPathByMap.get(mapId);
        if (baseIdByPath == null || baseIdByPath.isEmpty()) {
            return 0;
        }
        for (Map.Entry<Integer, Integer> entry : baseIdByPath.entrySet()) {
            if (entry.getValue() == objIdx) {
                return entry.getKey();
            }
        }
        return 0;
    }

    /** 指定地图登记过的基地 objIdx 列表（供启动日志核对）。 */
    public List<Long> listBaseObjIdx(int mapId) {
        TreeMap<Integer, Integer> baseIdByPath = baseIdByPathByMap.get(mapId);
        if (baseIdByPath == null) {
            return Collections.emptyList();
        }
        List<Long> result = new ArrayList<>();
        for (Integer baseId : baseIdByPath.values()) {
            if (!result.contains(baseId.longValue())) {
                result.add(baseId.longValue());
            }
        }
        return result;
    }

    /** 运行时注册（供测试或动态加载使用）。 */
    public void register(int mapId, int pathId, int baseId) {
        if (mapId <= 0 || pathId <= 0 || baseId <= 0) {
            return;
        }
        baseIdByPathByMap.computeIfAbsent(mapId, k -> new TreeMap<>()).put(pathId, baseId);
    }

    // ------------------------------------------------------------------------
    // XML 加载
    // ------------------------------------------------------------------------

    private void loadDefaults() {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                log.warn("MapBaseConfig not found on classpath: {}", RESOURCE);
                return;
            }
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            doc.getDocumentElement().normalize();
            NodeList nodeList = doc.getElementsByTagName("info");

            for (int i = 0; i < nodeList.getLength(); i++) {
                Element elem = (Element) nodeList.item(i);
                int mapId = parseInt(elem.getAttribute("MapID"));
                int pathId = parseInt(getTagValue(elem, "WayID"));
                int baseId = parseInt(getTagValue(elem, "BaseID"));
                if (mapId <= 0 || pathId <= 0 || baseId <= 0) {
                    continue;
                }
                // 与 C++ 一致：重复 (mapId, pathId) 只保留第一条
                baseIdByPathByMap.computeIfAbsent(mapId, k -> new TreeMap<>()).putIfAbsent(pathId, baseId);
            }
            log.info("Loaded MapBaseConfig: {} maps, {} entries ({})",
                    baseIdByPathByMap.size(), countTotal(), RESOURCE);
        } catch (Exception e) {
            log.warn("Failed to load MapBaseConfig from {}", RESOURCE, e);
        }
    }

    private int countTotal() {
        int total = 0;
        for (TreeMap<Integer, Integer> m : baseIdByPathByMap.values()) {
            total += m.size();
        }
        return total;
    }

    private static String getTagValue(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        if (list.getLength() == 0) {
            return "";
        }
        return list.item(0).getTextContent() == null ? "" : list.item(0).getTextContent().trim();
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
}

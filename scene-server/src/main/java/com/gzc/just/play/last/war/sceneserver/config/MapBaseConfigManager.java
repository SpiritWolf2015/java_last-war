package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
@Singleton
public class MapBaseConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapBaseConfigManager.class);

    /** mapId -> (pathId -> baseId)，按 pathId 升序（对齐 C++ 的 std::map 有序语义）。 */
    private final Map<Integer, TreeMap<Integer, Integer>> baseIdByPathByMap = new HashMap<>();

    /** mapId -> (pathId -> 兵线出兵配置)，按 pathId 升序（对齐 C++ 的 std::map 有序语义）。 */
    private final Map<Integer, TreeMap<Integer, SolderBornCfg>> solderBornCfgByPathByMap = new HashMap<>();

    @Inject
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
        var byPath = baseIdByPathByMap.get(mapId);
        if (byPath == null) {
            byPath = new TreeMap<>();
            baseIdByPathByMap.put(mapId, byPath);
        }
        byPath.put(pathId, baseId);
    }

    // ------------------------------------------------------------------------
    // 兵线出兵配置（对齐 C++ SMapSolderInfoCfg，供 OnBornNPCFunc 使用）
    // ------------------------------------------------------------------------

    /** 查询某条兵线的出兵配置；未配置返回 null。 */
    public SolderBornCfg getSolderBornCfg(int mapId, int pathId) {
        if (mapId <= 0 || pathId <= 0) {
            return null;
        }
        TreeMap<Integer, SolderBornCfg> cfgByPath = solderBornCfgByPathByMap.get(mapId);
        return cfgByPath == null ? null : cfgByPath.get(pathId);
    }

    /** 指定地图的全部兵线出兵配置，按 pathId 升序（对齐 C++ 遍历 std::map<pathId, ...> 的顺序）。 */
    public List<SolderBornCfg> listSolderBornCfg(int mapId) {
        if (mapId <= 0) {
            return Collections.emptyList();
        }
        TreeMap<Integer, SolderBornCfg> cfgByPath = solderBornCfgByPathByMap.get(mapId);
        if (cfgByPath == null || cfgByPath.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(cfgByPath.values()));
    }

    /** 运行时注册兵线出兵配置（供测试或动态加载使用）。 */
    public void registerSolderBornCfg(int mapId, SolderBornCfg cfg) {
        if (mapId <= 0 || cfg == null || cfg.pathId() <= 0) {
            return;
        }
        var byPath = solderBornCfgByPathByMap.get(mapId);
        if (byPath == null) {
            byPath = new TreeMap<>();
            solderBornCfgByPathByMap.put(mapId, byPath);
        }
        byPath.put(cfg.pathId(), cfg);
    }

    // ------------------------------------------------------------------------
    // XML 加载
    // ------------------------------------------------------------------------

    private void loadDefaults() {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
            .getResourceAsStream(MapBaseCfgConsts.RESOURCE)) {
            if (in == null) {
                LOGGER.warn("MapBaseConfig not found on classpath: {}", MapBaseCfgConsts.RESOURCE);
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
                var byPathBase = baseIdByPathByMap.get(mapId);
                if (byPathBase == null) {
                    byPathBase = new TreeMap<>();
                    baseIdByPathByMap.put(mapId, byPathBase);
                }
                byPathBase.putIfAbsent(pathId, baseId);

                // 同一条 info 里再解一份兵线出兵配置（对齐 C++ SMapSolderInfoCfg）
                SolderBornCfg solderCfg = new SolderBornCfg(
                    pathId,
                    baseId,
                    parseInt(getTagValue(elem, "BatmanTotal")),
                    parseLong(getTagValue(elem, "BatchBatmanInterval")),
                    parseLong(getTagValue(elem, "SingleBatmanInterval")),
                    parseInt(getTagValue(elem, "SiegeVehicles")),
                    parseIntList(getTagValue(elem, "BatmanID")),
                    parseInt(getTagValue(elem, "SiegeVehiclesID")),
                    parseIntList(getTagValue(elem, "SuperBatmanID")),
                    parseVector(getTagValue(elem, "BatmanOrientation")),
                    parsePosition(getTagValue(elem, "SoliderBornPoint")),
                    parseIntList(getTagValue(elem, "SuperBatmanAltar")),
                    parseInt(getTagValue(elem, "SuperBatmanWay")));
                var byPathSolder = solderBornCfgByPathByMap.get(mapId);
                if (byPathSolder == null) {
                    byPathSolder = new TreeMap<>();
                    solderBornCfgByPathByMap.put(mapId, byPathSolder);
                }
                byPathSolder.putIfAbsent(pathId, solderCfg);
            }
            LOGGER.info("Loaded MapBaseConfig: {} maps, {} entries, solderWays={} ({})",
                baseIdByPathByMap.size(), countTotal(), countSolderWays(), MapBaseCfgConsts.RESOURCE);
        } catch (Exception e) {
            LOGGER.warn("Failed to load MapBaseConfig from {}", MapBaseCfgConsts.RESOURCE, e);
        }
    }

    private int countTotal() {
        int total = 0;
        for (TreeMap<Integer, Integer> m : baseIdByPathByMap.values()) {
            total += m.size();
        }
        return total;
    }

    private int countSolderWays() {
        int total = 0;
        for (TreeMap<Integer, SolderBornCfg> m : solderBornCfgByPathByMap.values()) {
            total += m.size();
        }
        return total;
    }

    private static long parseLong(String s) {
        if (s == null || s.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** 逗号分隔的整数列表（对齐 C++ boost::split + atoi）。 */
    private static List<Integer> parseIntList(String s) {
        if (s == null || s.isBlank()) {
            return Collections.emptyList();
        }
        String[] parts = s.split(",");
        List<Integer> result = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            result.add(parseInt(part.trim()));
        }
        return Collections.unmodifiableList(result);
    }

    /** 逗号分隔的三元组 → 位置（对齐 C++ SoliderBornPoint）。 */
    private static Position parsePosition(String s) {
        double[] v = parseTriple(s);
        return new Position(v[0], v[1], v[2]);
    }

    /** 逗号分隔的三元组 → 朝向（对齐 C++ BatmanOrientation）。 */
    private static Vector3 parseVector(String s) {
        double[] v = parseTriple(s);
        return new Vector3(v[0], v[1], v[2]);
    }

    private static double[] parseTriple(String s) {
        if (s == null || s.isBlank()) {
            return new double[]{0, 0, 0};
        }
        String[] parts = s.split(",");
        double[] result = new double[]{0, 0, 0};
        for (int i = 0; i < result.length && i < parts.length; i++) {
            try {
                result[i] = Double.parseDouble(parts[i].trim());
            } catch (NumberFormatException e) {
                result[i] = 0;
            }
        }
        return result;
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

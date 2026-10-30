package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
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
 * 祭坛出兵配置管理器（对齐 C++ `GetSSAltarSolderPosInfo` + `GetSSSolderSearPathPointCfg` + `eDelay_AltarSolder`）。
 *
 * - 祭坛出生点/间隔/最大数量：`map/SS_AltarConfig.xml`
 * - 士兵路径点：`map/SS_SoldierWaypoints.xml`
 * - 首次出兵延迟：`map/SS_DelayConfig.xml`
 */
@Component
public class AltarBornNpcConfigManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(AltarBornNpcConfigManager.class);

    public record AltarBornNpcCfg(
            int altarId,
            int pathId,
            long bornSpaceTimeMillis,
            int bornNum,
            int maxBornNum,
            Position bornPos,
            Vector3 bornDir,
            List<Position> pathPoints
    ) {
    }

    public record AltarDelayCfg(long firstBornDelayMillis) {
    }

    private final Map<Integer, Map<Integer, AltarBornNpcCfg>> cfgByMapAndAltar = new ConcurrentHashMap<>();
    private final Map<Integer, Map<Integer, List<Position>>> pathByMapAndWay = new ConcurrentHashMap<>();
    /** (mapId, wayId) -> 兵线阵营（对齐 C++ SSolderGoWayPointCfg::camp，源 SS_SoldierWaypoints.xml 的 Camp）。 */
    private final Map<Integer, Map<Integer, Integer>> campByMapAndWay = new ConcurrentHashMap<>();
    private final Map<Integer, AltarDelayCfg> delayCfgByMap = new ConcurrentHashMap<>();
    /** mapId -> 兵线首兵延迟（对齐 C++ eDelay_Solder，源 SS_DelayConfig.xml 的 BatmanDelay）。 */
    private final Map<Integer, Long> solderDelayByMap = new ConcurrentHashMap<>();

    public AltarBornNpcConfigManager() {
        loadDefaults();
    }

    public AltarBornNpcCfg getConfig(int mapId, int altarId) {
        Map<Integer, AltarBornNpcCfg> altarMap = cfgByMapAndAltar.get(mapId);
        if (altarMap == null) {
            return null;
        }
        return altarMap.get(altarId);
    }

    public List<AltarBornNpcCfg> getConfigs(int mapId) {
        Map<Integer, AltarBornNpcCfg> altarMap = cfgByMapAndAltar.get(mapId);
        if (altarMap == null || altarMap.isEmpty()) {
            return List.of();
        }
        List<AltarBornNpcCfg> list = new ArrayList<>(altarMap.values());
        list.sort(Comparator.comparingInt(AltarBornNpcCfg::altarId));
        return Collections.unmodifiableList(list);
    }

    public AltarDelayCfg getDelayConfig(int mapId) {
        return delayCfgByMap.get(mapId);
    }

    public long getFirstBornDelayMillis(int mapId) {
        AltarDelayCfg cfg = delayCfgByMap.get(mapId);
        return cfg != null ? Math.max(0L, cfg.firstBornDelayMillis()) : 0L;
    }

    /** 兵线首兵延迟（对齐 C++ {@code GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)}，源 {@code BatmanDelay}）。 */
    public long getFirstSolderBornDelayMillis(int mapId) {
        Long delay = solderDelayByMap.get(mapId);
        return delay != null ? Math.max(0L, delay) : 0L;
    }

    /** 兵线路径点（对齐 C++ {@code SSolderGoWayPointCfg::vecPoint}）。 */
    public List<Position> getPathPoints(int mapId, int wayId) {
        if (mapId <= 0 || wayId <= 0) {
            return List.of();
        }
        Map<Integer, List<Position>> byWay = pathByMapAndWay.get(mapId);
        if (byWay == null) {
            return List.of();
        }
        List<Position> points = byWay.get(wayId);
        return points == null ? List.of() : points;
    }

    /** 兵线阵营（对齐 C++ {@code SSolderGoWayPointCfg::camp}）；未配置返回 0（C++ {@code eGOCamp_AllPeace}）。 */
    public int getPathCamp(int mapId, int wayId) {
        if (mapId <= 0 || wayId <= 0) {
            return 0;
        }
        Map<Integer, Integer> byWay = campByMapAndWay.get(mapId);
        if (byWay == null) {
            return 0;
        }
        return byWay.getOrDefault(wayId, 0);
    }

    /** 运行时注册兵线阵营（供测试或动态加载使用）。 */
    public void registerPathCamp(int mapId, int wayId, int camp) {
        if (mapId <= 0 || wayId <= 0) {
            return;
        }
        campByMapAndWay.computeIfAbsent(mapId, k -> new ConcurrentHashMap<>()).put(wayId, camp);
    }

    /** 运行时注册兵线首兵延迟（供测试或动态加载使用）。 */
    public void registerSolderDelay(int mapId, long firstSolderBornDelayMillis) {
        if (mapId <= 0) {
            return;
        }
        solderDelayByMap.put(mapId, Math.max(0L, firstSolderBornDelayMillis));
    }

    public void registerPath(int mapId, int wayId, List<Position> pathPoints) {
        if (mapId <= 0 || wayId <= 0 || pathPoints == null || pathPoints.isEmpty()) {
            return;
        }
        List<Position> copy = new ArrayList<>(pathPoints.size());
        for (Position p : pathPoints) {
            if (p == null) {
                continue;
            }
            copy.add(new Position(p.getX(), p.getY(), p.getZ()));
        }
        if (copy.isEmpty()) {
            return;
        }
        pathByMapAndWay
                .computeIfAbsent(mapId, k -> new ConcurrentHashMap<>())
                .put(wayId, Collections.unmodifiableList(copy));
    }

    public void registerConfig(int mapId, int altarId, int pathId, long bornSpaceTimeMillis, int bornNum,
                               int maxBornNum, Position bornPos, Vector3 bornDir) {
        if (mapId <= 0 || altarId <= 0 || pathId <= 0 || bornPos == null || bornDir == null) {
            return;
        }
        List<Position> pathPoints = pathByMapAndWay.getOrDefault(mapId, Map.of()).get(pathId);
        if (pathPoints == null || pathPoints.isEmpty()) {
            pathPoints = List.of();
        }
        AltarBornNpcCfg cfg = new AltarBornNpcCfg(
                altarId,
                pathId,
                Math.max(0L, bornSpaceTimeMillis),
                Math.max(1, bornNum),
                maxBornNum,
                new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()),
                new Vector3(bornDir.getX(), bornDir.getY(), bornDir.getZ()),
                Collections.unmodifiableList(new ArrayList<>(pathPoints))
        );
        cfgByMapAndAltar.computeIfAbsent(mapId, k -> new ConcurrentHashMap<>()).put(altarId, cfg);
    }

    public void registerDelay(int mapId, long firstBornDelayMillis) {
        if (mapId <= 0) {
            return;
        }
        delayCfgByMap.put(mapId, new AltarDelayCfg(Math.max(0L, firstBornDelayMillis)));
    }

    private void loadDefaults() {
        boolean pathLoaded = loadPathFromClasspathXml("map/SS_SoldierWaypoints.xml");
        boolean cfgLoaded = loadConfigFromClasspathXml("map/SS_AltarConfig.xml");
        boolean delayLoaded = loadDelayFromClasspathXml("map/SS_DelayConfig.xml");
        if (!pathLoaded || !cfgLoaded || !delayLoaded) {
            loadFallbackDefaults();
        }
    }

    private boolean loadPathFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Altar path config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("MapID"));
                int wayId = parseInt(text(info, "WayID"));
                List<Position> points = parsePositions(text(info, "Coordinate"), ";");
                registerPath(mapId, wayId, points);
                // 兵线阵营（C++ LoadSSMapPathPointCfg 里与 Coordinate 同级解析，SSCfgMgrExt.cpp:132-134）
                registerPathCamp(mapId, wayId, parseInt(text(info, "Camp")));
            }
            LOGGER.info("Loaded altar path config: mapCount={}", pathByMapAndWay.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load altar path config from {}", path, e);
            return false;
        }
    }

    private boolean loadConfigFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Altar born config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("MapID"));
                int altarId = parseInt(text(info, "AltarID"));
                int pathId = parseInt(text(info, "WayID"));
                long bornSpace = parseLong(text(info, "BatmanInterval"));
                int bornNum = Math.max(1, parseInt(text(info, "BatmanNumber")));
                int maxBornNum = parseInt(text(info, "batmanMaximum"));
                Position bornPos = parsePosition(text(info, "BatmanBirthCoordinates"));
                Vector3 bornDir = parseVector(text(info, "BatmanOrientation"), new Vector3(1, 0, -0.1));
                registerConfig(mapId, altarId, pathId, bornSpace, bornNum, maxBornNum, bornPos, bornDir);
            }
            LOGGER.info("Loaded altar born config: mapCount={}", cfgByMapAndAltar.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load altar born config from {}", path, e);
            return false;
        }
    }

    private boolean loadDelayFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Altar delay config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("MapID"));
                registerDelay(mapId, parseLong(text(info, "AltarDelay")));
                // 兵线首兵延迟（C++ eDelay_Solder，SSBattle_Func.cpp:229-231）
                registerSolderDelay(mapId, parseLong(text(info, "BatmanDelay")));
            }
            LOGGER.info("Loaded altar delay config: mapCount={}, solderDelayMapCount={}",
                    delayCfgByMap.size(), solderDelayByMap.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load altar delay config from {}", path, e);
            return false;
        }
    }

    private static String text(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes == null || nodes.getLength() < 1) {
            return "";
        }
        return nodes.item(0).getTextContent();
    }

    private static int parseInt(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (Exception e) {
            return 0L;
        }
    }

    private static Position parsePosition(String value) {
        if (value == null || value.isBlank()) {
            return new Position(0, 0, 0);
        }
        String[] arr = value.split(",");
        if (arr.length < 3) {
            return new Position(0, 0, 0);
        }
        return new Position(parseDouble(arr[0]), parseDouble(arr[1]), parseDouble(arr[2]));
    }

    private static List<Position> parsePositions(String value, String separatorRegex) {
        List<Position> list = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return list;
        }
        String[] arr = value.split(separatorRegex);
        for (String s : arr) {
            if (s == null || s.isBlank()) {
                continue;
            }
            list.add(parsePosition(s));
        }
        return list;
    }

    private static Vector3 parseVector(String value, Vector3 fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String[] arr = value.split(",");
        if (arr.length < 3) {
            return fallback;
        }
        return new Vector3(parseDouble(arr[0]), parseDouble(arr[1]), parseDouble(arr[2]));
    }

    private static double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private void loadFallbackDefaults() {
        registerPath(1000, 1, List.of(
                new Position(10000, 6006, 10083),
                new Position(11184, 6006, 10383),
                new Position(12363, 6006, 10083),
                new Position(13468, 6006, 10083),
                new Position(14591, 6006, 10009),
                new Position(15759, 6006, 10009),
                new Position(16759, 6006, 10009),
                new Position(17859, 6006, 10009),
                new Position(19159, 6006, 10009),
                new Position(20359, 6006, 10009),
                new Position(21759, 6006, 10009),
                new Position(22759, 6006, 10009)
        ));
        registerPath(1000, 2, List.of(
                new Position(21759, 6006, 10009),
                new Position(20359, 6006, 10009),
                new Position(19159, 6006, 10009),
                new Position(17859, 6006, 10009),
                new Position(16759, 6006, 10009),
                new Position(15759, 6006, 10009),
                new Position(14591, 6006, 10083),
                new Position(13468, 6006, 10083),
                new Position(12363, 6006, 10083),
                new Position(11184, 6006, 10383),
                new Position(10000, 6006, 10083),
                new Position(8500, 6006, 10083),
                new Position(7200, 6006, 10083)
        ));
        registerConfig(1000, 102, 1, 30000, 1, -1,
                new Position(8334, 6006, 9182), new Vector3(1, 0, -0.1));
        registerConfig(1000, 103, 1, 30000, 1, -1,
                new Position(8334, 6006, 10955), new Vector3(1, 0, -0.1));
        registerConfig(1000, 107, 2, 30000, 1, -1,
                new Position(21549, 6006, 11000), new Vector3(-1, 0, -0.1));
        registerConfig(1000, 108, 2, 30000, 1, -1,
                new Position(21519, 6006, 9147), new Vector3(-1, 0, -0.1));
        registerPathCamp(1000, 1, 1);
        registerPathCamp(1000, 2, 2);
        registerDelay(1000, 3000);
        registerSolderDelay(1000, 0L);
        LOGGER.warn("Altar born fallback defaults loaded: cfgMapCount={}, delayMapCount={}", cfgByMapAndAltar.size(), delayCfgByMap.size());
    }
}

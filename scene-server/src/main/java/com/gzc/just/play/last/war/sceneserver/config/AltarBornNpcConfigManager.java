package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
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
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.PositionSnapshot;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.PositionView;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 祭坛出兵配置管理器（对齐 C++ `GetSSAltarSolderPosInfo` + `GetSSSolderSearPathPointCfg` + `eDelay_AltarSolder`）。
 *
 * - 祭坛出生点/间隔/最大数量：`map/SS_AltarConfig.xml`
 * - 士兵路径点：`map/SS_SoldierWaypoints.xml`
 * - 首次出兵延迟：`map/SS_DelayConfig.xml`
 */
@Singleton
public final class AltarBornNpcConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(AltarBornNpcConfigManager.class);

    private final Map<Integer, Map<Integer, AltarBornNpcCfg>> cfgByMapAndAltar;

    private final Map<Integer, Map<Integer, List<PositionView>>> pathByMapAndWay;

    /** (mapId, wayId) -> 兵线阵营（对齐 C++ SSolderGoWayPointCfg::camp，源 SS_SoldierWaypoints.xml 的 Camp）。 */
    private final Map<Integer, Map<Integer, Integer>> campByMapAndWay;

    private final Map<Integer, AltarDelayCfg> delayCfgByMap;

    /** mapId -> 兵线首兵延迟（对齐 C++ eDelay_Solder，源 SS_DelayConfig.xml 的 BatmanDelay）。 */
    private final Map<Integer, Long> solderDelayByMap;

    @Inject
    public AltarBornNpcConfigManager() {
        Map<Integer, Map<Integer, AltarBornNpcCfg>> cfg = new HashMap<>();
        Map<Integer, Map<Integer, List<PositionView>>> paths = new HashMap<>();
        Map<Integer, Map<Integer, Integer>> camps = new HashMap<>();
        Map<Integer, AltarDelayCfg> delays = new HashMap<>();
        Map<Integer, Long> solderDelays = new HashMap<>();
        loadDefaults(cfg, paths, camps, delays, solderDelays);
        Map<Integer, Map<Integer, AltarBornNpcCfg>> cfgSnapshot = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, AltarBornNpcCfg>> entry : cfg.entrySet()) {
            cfgSnapshot.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        Map<Integer, Map<Integer, List<PositionView>>> pathSnapshot = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, List<PositionView>>> entry : paths.entrySet()) {
            Map<Integer, List<PositionView>> byWay = new HashMap<>();
            for (Map.Entry<Integer, List<PositionView>> way : entry.getValue().entrySet()) {
                byWay.put(way.getKey(), List.copyOf(way.getValue()));
            }
            pathSnapshot.put(entry.getKey(), Map.copyOf(byWay));
        }
        Map<Integer, Map<Integer, Integer>> campSnapshot = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, Integer>> entry : camps.entrySet()) {
            campSnapshot.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        this.cfgByMapAndAltar = Map.copyOf(cfgSnapshot);
        this.pathByMapAndWay = Map.copyOf(pathSnapshot);
        this.campByMapAndWay = Map.copyOf(campSnapshot);
        this.delayCfgByMap = Map.copyOf(delays);
        this.solderDelayByMap = Map.copyOf(solderDelays);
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
        list.sort(new AltarBornNpcCfgIdComparator());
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
        Map<Integer, List<PositionView>> byWay = pathByMapAndWay.get(mapId);
        if (byWay == null) {
            return List.of();
        }
        List<PositionView> points = byWay.get(wayId);
        if (points == null || points.isEmpty()) {
            return List.of();
        }
        List<Position> restored = new ArrayList<>(points.size());
        for (PositionView point : points) {
            restored.add(point instanceof PositionSnapshot snapshot
                ? snapshot.toPosition()
                : new Position(point.getX(), point.getY(), point.getZ()));
        }
        return Collections.unmodifiableList(restored);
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

    /** 构造期装载兵线阵营：只写构造期局部容器，发布后不可达。 */
    private void registerPathCamp(Map<Integer, Map<Integer, Integer>> camps, int mapId, int wayId, int camp) {
        if (mapId <= 0 || wayId <= 0) {
            return;
        }
        var byWay = camps.get(mapId);
        if (byWay == null) {
            byWay = new HashMap<>();
            camps.put(mapId, byWay);
        }
        byWay.put(wayId, camp);
    }

    /** 构造期装载兵线首兵延迟：只写构造期局部容器，发布后不可达。 */
    private void registerSolderDelay(Map<Integer, Long> solderDelays, int mapId, long firstSolderBornDelayMillis) {
        if (mapId <= 0) {
            return;
        }
        solderDelays.put(mapId, Math.max(0L, firstSolderBornDelayMillis));
    }

    private void registerPath(Map<Integer, Map<Integer, List<PositionView>>> paths,
        int mapId, int wayId, List<Position> pathPoints) {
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
        var byWay = paths.get(mapId);
        if (byWay == null) {
            byWay = new HashMap<>();
            paths.put(mapId, byWay);
        }
        List<PositionView> viewCopy = new ArrayList<>(copy.size());
        for (Position point : copy) {
            viewCopy.add(new PositionSnapshot(point));
        }
        byWay.put(wayId, Collections.unmodifiableList(viewCopy));
    }

    private void registerConfig(Map<Integer, Map<Integer, AltarBornNpcCfg>> configs,
        Map<Integer, Map<Integer, List<PositionView>>> paths,
        int mapId, int altarId, int pathId, long bornSpaceTimeMillis, int bornNum,
        int maxBornNum, Position bornPos, Vector3 bornDir) {
        if (mapId <= 0 || altarId <= 0 || pathId <= 0 || bornPos == null || bornDir == null) {
            return;
        }
        List<PositionView> viewPoints = paths.getOrDefault(mapId, Map.of()).get(pathId);
        List<Position> pathPoints = new ArrayList<>();
        if (viewPoints != null) {
            for (PositionView point : viewPoints) {
                pathPoints.add(point instanceof PositionSnapshot snapshot
                    ? snapshot.toPosition()
                    : new Position(point.getX(), point.getY(), point.getZ()));
            }
        }
        AltarBornNpcCfg cfg = new AltarBornNpcCfg(
            altarId,
            pathId,
            Math.max(0L, bornSpaceTimeMillis),
            Math.max(1, bornNum),
            maxBornNum,
            new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()),
            new Vector3(bornDir.getX(), bornDir.getY(), bornDir.getZ()),
            Collections.unmodifiableList(new ArrayList<>(pathPoints)));
        var byAltar = configs.get(mapId);
        if (byAltar == null) {
            byAltar = new HashMap<>();
            configs.put(mapId, byAltar);
        }
        byAltar.put(altarId, cfg);
    }

    private void registerDelay(Map<Integer, AltarDelayCfg> delays, int mapId, long firstBornDelayMillis) {
        if (mapId <= 0) {
            return;
        }
        delays.put(mapId, new AltarDelayCfg(Math.max(0L, firstBornDelayMillis)));
    }

    private void loadDefaults(Map<Integer, Map<Integer, AltarBornNpcCfg>> cfg,
        Map<Integer, Map<Integer, List<PositionView>>> paths,
        Map<Integer, Map<Integer, Integer>> camps,
        Map<Integer, AltarDelayCfg> delays, Map<Integer, Long> solderDelays) {
        boolean pathLoaded = loadPathFromClasspathXml("map/SS_SoldierWaypoints.xml", paths, camps);
        boolean cfgLoaded = loadConfigFromClasspathXml("map/SS_AltarConfig.xml", cfg, paths);
        boolean delayLoaded = loadDelayFromClasspathXml("map/SS_DelayConfig.xml", delays, solderDelays);
        if (!pathLoaded || !cfgLoaded || !delayLoaded) {
            loadFallbackDefaults(cfg, paths, camps, delays, solderDelays);
        }
    }

    private boolean loadPathFromClasspathXml(String path,
        Map<Integer, Map<Integer, List<PositionView>>> paths,
        Map<Integer, Map<Integer, Integer>> camps) {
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
                registerPath(paths, mapId, wayId, points);
                // 兵线阵营（C++ LoadSSMapPathPointCfg 里与 Coordinate 同级解析，SSCfgMgrExt.cpp:132-134）
                registerPathCamp(camps, mapId, wayId, parseInt(text(info, "Camp")));
            }
            LOGGER.info("Loaded altar path config: mapCount={}", paths.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load altar path config from {}", path, e);
            return false;
        }
    }

    private boolean loadConfigFromClasspathXml(String path,
        Map<Integer, Map<Integer, AltarBornNpcCfg>> cfg,
        Map<Integer, Map<Integer, List<PositionView>>> paths) {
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
                registerConfig(cfg, paths, mapId, altarId, pathId, bornSpace, bornNum, maxBornNum,
                    bornPos, bornDir);
            }
            LOGGER.info("Loaded altar born config: mapCount={}", cfg.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load altar born config from {}", path, e);
            return false;
        }
    }

    private boolean loadDelayFromClasspathXml(String path,
        Map<Integer, AltarDelayCfg> delays, Map<Integer, Long> solderDelays) {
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
                registerDelay(delays, mapId, parseLong(text(info, "AltarDelay")));
                // 兵线首兵延迟（C++ eDelay_Solder，SSBattle_Func.cpp:229-231）
                registerSolderDelay(solderDelays, mapId, parseLong(text(info, "BatmanDelay")));
            }
            LOGGER.info("Loaded altar delay config: mapCount={}, solderDelayMapCount={}",
                delays.size(), solderDelays.size());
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

    private void loadFallbackDefaults(Map<Integer, Map<Integer, AltarBornNpcCfg>> cfg,
        Map<Integer, Map<Integer, List<PositionView>>> paths,
        Map<Integer, Map<Integer, Integer>> camps,
        Map<Integer, AltarDelayCfg> delays, Map<Integer, Long> solderDelays) {
        registerPath(paths, 1000, 1, List.of(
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
            new Position(22759, 6006, 10009)));
        registerPath(paths, 1000, 2, List.of(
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
            new Position(7200, 6006, 10083)));
        registerConfig(cfg, paths, 1000, 102, 1, 30000, 1, -1,
            new Position(8334, 6006, 9182), new Vector3(1, 0, -0.1));
        registerConfig(cfg, paths, 1000, 103, 1, 30000, 1, -1,
            new Position(8334, 6006, 10955), new Vector3(1, 0, -0.1));
        registerConfig(cfg, paths, 1000, 107, 2, 30000, 1, -1,
            new Position(21549, 6006, 11000), new Vector3(-1, 0, -0.1));
        registerConfig(cfg, paths, 1000, 108, 2, 30000, 1, -1,
            new Position(21519, 6006, 9147), new Vector3(-1, 0, -0.1));
        registerPathCamp(camps, 1000, 1, 1);
        registerPathCamp(camps, 1000, 2, 2);
        registerDelay(delays, 1000, 3000);
        registerSolderDelay(solderDelays, 1000, 0L);
        LOGGER.warn("Altar born fallback defaults loaded: cfgMapCount={}, delayMapCount={}", cfg.size(),
            delays.size());
    }
}

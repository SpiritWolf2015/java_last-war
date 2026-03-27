package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通用野怪配置管理器（对齐 C++ `GetWildMonsterCfg` + `GetSSMapFuncDelayTimeCfg`）。
 *
 * - 刷新点配置：`map/SS_CreepsConfig.xml`
 * - 等级延迟配置：`map/SS_DelayConfig.xml`（eDelay_PrimaryMonster / eDelay_HightMonster）
 */
public class CommonWildMonsterConfigManager {

    private static final Logger log = LoggerFactory.getLogger(CommonWildMonsterConfigManager.class);
    private static final CommonWildMonsterConfigManager INSTANCE = new CommonWildMonsterConfigManager();

    public static CommonWildMonsterConfigManager getInstance() {
        return INSTANCE;
    }

    public record CommonWildMonsterSpawnCfg(
            int pointId,
            int level,
            List<Integer> npcTypeIds,
            int num,
            boolean random,
            Position bornPos,
            Vector3 bornDir,
            long refreshTimeMillis
    ) {
    }

    public record WildMonsterDelayCfg(long primaryMonsterDelayMillis,
                                      long highMonsterDelayMillis,
                                      long batmanDelayMillis) {
    }


    private final Map<Integer, Map<Integer, CommonWildMonsterSpawnCfg>> spawnCfgByMap = new ConcurrentHashMap<>();
    private final Map<Integer, WildMonsterDelayCfg> delayCfgByMap = new ConcurrentHashMap<>();

    private CommonWildMonsterConfigManager() {
        loadDefaults();
    }

    /**
     * 把指定 map 的通用野怪配置应用到 battle（对齐 C++ InitBattleParamCfg + DoWildMonsterBorn 查表）。
     */
    public void applyToSession(int mapId, BattleSession session) {
        if (mapId <= 0 || session == null) {
            return;
        }
        for (CommonWildMonsterSpawnCfg cfg : getSpawnConfigs(mapId)) {
            session.registerCommonWildMonsterSpawnPoint(
                    cfg.pointId(),
                    cfg.level(),
                    cfg.npcTypeIds(),
                    cfg.num(),
                    cfg.random(),
                    cfg.bornPos(),
                    cfg.bornDir(),
                    cfg.refreshTimeMillis()
            );
        }

        WildMonsterDelayCfg delayCfg = getDelayConfig(mapId);
        if (delayCfg != null) {
            // 对齐 C++：eDelay_PrimaryMonster -> low(1), eDelay_HightMonster -> middle(2)
            session.setCommonWildMonsterLevelDelay(1, delayCfg.primaryMonsterDelayMillis());
            session.setCommonWildMonsterLevelDelay(2, delayCfg.highMonsterDelayMillis());
            session.setBattleRushDelayMillis(delayCfg.batmanDelayMillis());
        }

    }

    public List<CommonWildMonsterSpawnCfg> getSpawnConfigs(int mapId) {
        Map<Integer, CommonWildMonsterSpawnCfg> pointMap = spawnCfgByMap.get(mapId);
        if (pointMap == null || pointMap.isEmpty()) {
            return List.of();
        }
        List<CommonWildMonsterSpawnCfg> list = new ArrayList<>(pointMap.values());
        list.sort(Comparator.comparingInt(CommonWildMonsterSpawnCfg::pointId));
        return Collections.unmodifiableList(list);
    }

    public WildMonsterDelayCfg getDelayConfig(int mapId) {
        return delayCfgByMap.get(mapId);
    }

    public void registerSpawn(int mapId, CommonWildMonsterSpawnCfg cfg) {
        if (mapId <= 0 || cfg == null || cfg.pointId() <= 0 || cfg.npcTypeIds() == null || cfg.npcTypeIds().isEmpty()) {
            return;
        }
        Map<Integer, CommonWildMonsterSpawnCfg> pointMap = spawnCfgByMap.computeIfAbsent(mapId, k -> new ConcurrentHashMap<>());
        pointMap.put(cfg.pointId(), cfg);
    }

    public void registerDelay(int mapId, long primaryMonsterDelayMillis, long highMonsterDelayMillis) {
        registerDelay(mapId, primaryMonsterDelayMillis, highMonsterDelayMillis, 0L);
    }

    public void registerDelay(int mapId,
                              long primaryMonsterDelayMillis,
                              long highMonsterDelayMillis,
                              long batmanDelayMillis) {
        if (mapId <= 0) {
            return;
        }
        delayCfgByMap.put(mapId, new WildMonsterDelayCfg(
                Math.max(0, primaryMonsterDelayMillis),
                Math.max(0, highMonsterDelayMillis),
                Math.max(0, batmanDelayMillis)
        ));
    }


    private void loadDefaults() {
        boolean spawnLoaded = loadSpawnFromClasspathXml("map/SS_CreepsConfig.xml");
        boolean delayLoaded = loadDelayFromClasspathXml("map/SS_DelayConfig.xml");
        if (!spawnLoaded || !delayLoaded) {
            loadFallbackDefaults();
        }
    }

    private boolean loadSpawnFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                log.warn("Common wild monster spawn config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("MapID"));
                int pointId = parseInt(text(info, "ID"));
                int level = parseInt(text(info, "MonsterLv"));
                int num = Math.max(1, parseInt(text(info, "MonsterNumber")));
                List<Integer> npcTypeIds = parseIntList(text(info, "MonsterID"), ",");
                Position bornPos = parsePosition(text(info, "BornCoordinates"));
                long refreshTimeMillis = Math.max(0, parseLong(text(info, "MonsterRefreshInterval")));
                boolean random = parseInt(text(info, "Random")) > 0;
                Vector3 bornDir = parseVector(text(info, "Orientation"), new Vector3(1, 0, 0));

                registerSpawn(mapId, new CommonWildMonsterSpawnCfg(
                        pointId,
                        Math.max(1, level),
                        Collections.unmodifiableList(npcTypeIds),
                        num,
                        random,
                        bornPos,
                        bornDir,
                        refreshTimeMillis
                ));
            }
            log.info("Loaded common wild monster spawn config: mapCount={}", spawnCfgByMap.size());
            return true;
        } catch (Exception e) {
            log.error("Failed to load common wild monster spawn config from {}", path, e);
            return false;
        }
    }

    private boolean loadDelayFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                log.warn("Common wild monster delay config not found on classpath: {}", path);
                return false;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("MapID"));
                long primaryDelay = parseLong(text(info, "MonsterDelay"));
                long highDelay = parseLong(text(info, "AdvancedmonsterDelay"));
                long batmanDelay = parseLong(text(info, "BatmanDelay"));
                registerDelay(mapId, primaryDelay, highDelay, batmanDelay);

            }
            log.info("Loaded common wild monster delay config: mapCount={}", delayCfgByMap.size());
            return true;
        } catch (Exception e) {
            log.error("Failed to load common wild monster delay config from {}", path, e);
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

    private static List<Integer> parseIntList(String value, String separatorRegex) {
        List<Integer> list = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return list;
        }
        String[] arr = value.split(separatorRegex);
        for (String s : arr) {
            int v = parseInt(s);
            if (v > 0) {
                list.add(v);
            }
        }
        return list;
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
        registerSpawn(1000, new CommonWildMonsterSpawnCfg(
                100,
                1,
                List.of(20001, 20002, 20003, 20004, 20005, 20006),
                1,
                true,
                new Position(9109, 6006, 7355),
                new Vector3(0.6, 0, 0.8),
                30000
        ));
        registerSpawn(1000, new CommonWildMonsterSpawnCfg(
                105,
                2,
                List.of(20007, 20008, 20009),
                1,
                true,
                new Position(10860, 6006, 15323),
                new Vector3(0.4, 0, -0.9),
                60000
        ));
        registerDelay(1000, 0, 60000, 0);

        log.warn("Common wild monster fallback defaults loaded: spawnMapCount={}, delayMapCount={}", spawnCfgByMap.size(), delayCfgByMap.size());
    }
}

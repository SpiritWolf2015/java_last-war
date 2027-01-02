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
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * Guide 出兵配置（对齐 C++ `SS_bornnpc.xml` / `SGuideSolderCfg`）。
 *
 * 结构：mapId -> stepId -> cfg。
 */
@Singleton
public final class GuideBornNpcConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideBornNpcConfigManager.class);

    /** 构造期一次性装载的只读快照：mapId -> stepId -> cfg。 */
    private final Map<Integer, Map<Integer, GuideBornNpcCfg>> cfgByMapAndStep;

    @Inject
    public GuideBornNpcConfigManager() {
        Map<Integer, Map<Integer, GuideBornNpcCfg>> loaded = new HashMap<>();
        loadDefaults(loaded);
        Map<Integer, Map<Integer, GuideBornNpcCfg>> snapshot = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, GuideBornNpcCfg>> entry : loaded.entrySet()) {
            snapshot.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        this.cfgByMapAndStep = Map.copyOf(snapshot);
    }

    public GuideBornNpcCfg getConfig(int mapId, int stepId) {
        Map<Integer, GuideBornNpcCfg> stepMap = cfgByMapAndStep.get(mapId);
        if (stepMap == null) {
            return null;
        }
        return stepMap.get(stepId);
    }

    private void register(Map<Integer, Map<Integer, GuideBornNpcCfg>> target,
        int mapId, int stepId, GuideBornNpcCfg cfg) {
        if (mapId <= 0 || stepId <= 0 || cfg == null || cfg.npcTypeIds() == null || cfg.npcTypeIds().isEmpty()) {
            return;
        }
        Map<Integer, GuideBornNpcCfg> stepMap = target.get(mapId);
        if (stepMap == null) {
            stepMap = new HashMap<>();
            var existing = target.putIfAbsent(mapId, stepMap);
            if (existing != null) {
                stepMap = existing;
            }
        }
        stepMap.put(stepId, cfg);
    }

    private void loadDefaults(Map<Integer, Map<Integer, GuideBornNpcCfg>> target) {
        boolean loaded = loadFromClasspathXml("guide/SS_bornnpc.xml", target);
        if (!loaded) {
            loadFallbackDefaults(target);
        }
    }

    private boolean loadFromClasspathXml(String path,
        Map<Integer, Map<Integer, GuideBornNpcCfg>> target) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Guide born npc config not found on classpath: {}", path);
                return false;
            }

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);

                int mapId = parseInt(info.getAttribute("mapid"));
                int stepId = parseInt(text(info, "taskid"));

                Position bornPos = parsePosition(text(info, "post"));
                Vector3 bornDir = parseVector(text(info, "dir"), new Vector3(1, 0, -0.1));
                int bornSpace = parseInt(text(info, "timespace"));
                int bornAhead = parseInt(text(info, "bornnumberspace"));
                int campId = parseInt(text(info, "camp"));
                int closeTaskId = parseInt(text(info, "closeborn"));
                String altarIds = text(info, "altarid");
                List<Integer> npcTypeIds = parseIntList(text(info, "ID"), ",");
                List<Position> pathPoints = parsePositions(text(info, "way"));

                GuideBornNpcCfg cfg = new GuideBornNpcCfg(
                    bornPos,
                    bornDir,
                    Math.max(0, bornSpace),
                    Math.max(0, bornAhead),
                    campId,
                    closeTaskId,
                    altarIds,
                    Collections.unmodifiableList(npcTypeIds),
                    Collections.unmodifiableList(pathPoints));
                register(target, mapId, stepId, cfg);
            }

            LOGGER.info("Loaded guide born npc config from classpath xml: mapCount={}", target.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load guide born npc config from {}", path, e);
            return false;
        }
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

    private static String text(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes == null || nodes.getLength() < 1) {
            return "";
        }
        return nodes.item(0).getTextContent();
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

    private static List<Position> parsePositions(String value) {
        List<Position> list = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return list;
        }
        String[] points = value.split(";");
        for (String p : points) {
            if (p == null || p.isBlank()) {
                continue;
            }
            list.add(parsePosition(p));
        }
        return list;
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

    private void loadFallbackDefaults(Map<Integer, Map<Integer, GuideBornNpcCfg>> target) {
        register(target, 1000, 15002, new GuideBornNpcCfg(
            new Position(7026, 6006, 10083),
            new Vector3(1, 0, -0.1),
            2000,
            25000,
            1,
            0,
            "102,103",
            List.of(20012, 20012, 20012, 20012, 20013),
            List.of()));
        LOGGER.warn("Guide born npc config fallback defaults loaded: mapCount={}", target.size());
    }
}

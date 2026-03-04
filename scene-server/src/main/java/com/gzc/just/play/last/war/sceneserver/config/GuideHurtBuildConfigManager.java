package com.gzc.just.play.last.war.sceneserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guide 建筑可受击配置（对齐 C++ `SS_BuildBeHurt.xml`）。
 *
 * 结构：mapId -> stepId -> cfgList。
 */
public class GuideHurtBuildConfigManager {

    private static final Logger log = LoggerFactory.getLogger(GuideHurtBuildConfigManager.class);
    private static final GuideHurtBuildConfigManager INSTANCE = new GuideHurtBuildConfigManager();

    public static GuideHurtBuildConfigManager getInstance() {
        return INSTANCE;
    }

    public record GuideHurtBuildCfg(int objType, int objNpcTypeId, int atkType) {
    }

    private final Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> cfgByMapAndStep = new ConcurrentHashMap<>();

    private GuideHurtBuildConfigManager() {
        loadDefaults();
    }

    public List<GuideHurtBuildCfg> getConfigs(int mapId, int stepId) {
        Map<Integer, List<GuideHurtBuildCfg>> stepMap = cfgByMapAndStep.get(mapId);
        if (stepMap == null) {
            return List.of();
        }
        List<GuideHurtBuildCfg> cfgs = stepMap.get(stepId);
        if (cfgs == null || cfgs.isEmpty()) {
            return List.of();
        }
        return cfgs;
    }

    public void register(int mapId, int stepId, int objType, int objNpcTypeId, int atkType) {
        if (mapId <= 0 || stepId <= 0 || objNpcTypeId <= 0) {
            return;
        }
        Map<Integer, List<GuideHurtBuildCfg>> stepMap = cfgByMapAndStep.computeIfAbsent(mapId, k -> new ConcurrentHashMap<>());
        List<GuideHurtBuildCfg> list = stepMap.computeIfAbsent(stepId, k -> Collections.synchronizedList(new ArrayList<>()));
        list.add(new GuideHurtBuildCfg(objType, objNpcTypeId, atkType));
    }

    private void loadDefaults() {
        boolean loaded = loadFromClasspathXml("guide/SS_BuildBeHurt.xml");
        if (!loaded) {
            loadFallbackDefaults();
        }
    }

    private boolean loadFromClasspathXml(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                log.warn("Guide hurt build config not found on classpath: {}", path);
                return false;
            }

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            NodeList infoList = doc.getElementsByTagName("info");
            for (int i = 0; i < infoList.getLength(); i++) {
                Element info = (Element) infoList.item(i);
                int mapId = parseInt(info.getAttribute("mapid"));
                int stepId = parseInt(text(info, "id"));
                int objType = parseInt(text(info, "object"));
                int objNpcTypeId = parseInt(text(info, "objectid"));
                int atkType = parseInt(text(info, "typeid"));
                register(mapId, stepId, objType, objNpcTypeId, atkType);
            }

            log.info("Loaded guide hurt build config from classpath xml: mapCount={}", cfgByMapAndStep.size());
            return true;
        } catch (Exception e) {
            log.error("Failed to load guide hurt build config from {}", path, e);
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

    private void loadFallbackDefaults() {
        register(1000, 90018, 1, 21019, 2);
        register(1000, 90021, 2, 21023, 3);
        register(1000, 90022, 3, 21021, 3);
        log.warn("Guide hurt build config fallback defaults loaded: mapCount={}", cfgByMapAndStep.size());
    }
}

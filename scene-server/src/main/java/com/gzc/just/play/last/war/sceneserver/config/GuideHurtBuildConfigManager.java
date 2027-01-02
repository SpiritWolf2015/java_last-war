package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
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
/**
 * Guide 建筑可受击配置（对齐 C++ `SS_BuildBeHurt.xml`）。
 *
 * 结构：mapId -> stepId -> cfgList。
 */
@Singleton
public final class GuideHurtBuildConfigManager implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideHurtBuildConfigManager.class);

    /** 构造期一次性装载的只读快照：mapId -> stepId -> cfgList。 */
    private final Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> cfgByMapAndStep;

    @Inject
    public GuideHurtBuildConfigManager() {
        Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> loaded = new HashMap<>();
        loadDefaults(loaded);
        Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> snapshot = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, List<GuideHurtBuildCfg>>> entry : loaded.entrySet()) {
            Map<Integer, List<GuideHurtBuildCfg>> steps = new HashMap<>();
            for (Map.Entry<Integer, List<GuideHurtBuildCfg>> step : entry.getValue().entrySet()) {
                steps.put(step.getKey(), List.copyOf(step.getValue()));
            }
            snapshot.put(entry.getKey(), Map.copyOf(steps));
        }
        this.cfgByMapAndStep = Map.copyOf(snapshot);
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

    private void register(Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> target,
        int mapId, int stepId, int objType, int objNpcTypeId, int atkType) {
        if (mapId <= 0 || stepId <= 0 || objNpcTypeId <= 0) {
            return;
        }
        Map<Integer, List<GuideHurtBuildCfg>> stepMap = target.get(mapId);
        if (stepMap == null) {
            stepMap = new HashMap<>();
            var existing = target.putIfAbsent(mapId, stepMap);
            if (existing != null) {
                stepMap = existing;
            }
        }
        List<GuideHurtBuildCfg> list = stepMap.get(stepId);
        if (list == null) {
            list = new ArrayList<>();
            var existingList = stepMap.putIfAbsent(stepId, list);
            if (existingList != null) {
                list = existingList;
            }
        }
        list.add(new GuideHurtBuildCfg(objType, objNpcTypeId, atkType));
    }

    private void loadDefaults(Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> target) {
        boolean loaded = loadFromClasspathXml("guide/SS_BuildBeHurt.xml", target);
        if (!loaded) {
            loadFallbackDefaults(target);
        }
    }

    private boolean loadFromClasspathXml(String path,
        Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> target) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Guide hurt build config not found on classpath: {}", path);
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
                register(target, mapId, stepId, objType, objNpcTypeId, atkType);
            }

            LOGGER.info("Loaded guide hurt build config from classpath xml: mapCount={}", target.size());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load guide hurt build config from {}", path, e);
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

    private void loadFallbackDefaults(Map<Integer, Map<Integer, List<GuideHurtBuildCfg>>> target) {
        register(target, 1000, 90018, 1, 21019, 2);
        register(target, 1000, 90021, 2, 21023, 3);
        register(target, 1000, 90022, 3, 21021, 3);
        LOGGER.warn("Guide hurt build config fallback defaults loaded: mapCount={}", target.size());
    }
}

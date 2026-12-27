package com.gzc.just.play.last.war.centralserver.config;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * AI 机器人名字表与可选头像表。
 *
 * <p>移植 C++：
 * <ul>
 *   <li>{@code CCSCfgMgr::LoadAiRobotName()}（{@code CSCfgMgr.cpp:2450-2481}）：读
 *       {@code ./CSConfig/AiRobotName.txt}，GB2312 转 UTF-8 后按逗号切分，去重成
 *       {@code m_cAiRobotNameMapForCheck}；去重后数量 ≤10 打 ERROR。</li>
 *   <li>{@code CCSCfgMgr::LoadHeadSelect()}（{@code CSCfgMgr.cpp:454-461}）：读
 *       {@code ./CSBattleMgr/HeadSelect.xml}，取每条 {@code <info>} 的 {@code Atlas_Num}
 *       入 {@code m_cHeroHeadMap}。</li>
 * </ul>
 *
 * <p>Java 侧资源为 UTF-8 无 BOM，不再做 GB2312 转码；其余语义与 C++ 一致。
 * 配置缺失即启动失败（与项目既有配置管理器一致）。
 */
@Singleton
public class AiRobotNameCfgManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public AiRobotNameCfgManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AiRobotNameCfgManager.class);

    private final List<String> aiRobotNames = new ArrayList<>();

    private final Set<String> aiRobotNameCheck = new HashSet<>();

    private final List<Integer> heroHeadIds = new ArrayList<>();

    /** 由启动壳显式调用。 */
    public void init() {
        loadAiRobotName();
        loadHeadSelect();
    }

    /** 加载 AI 中文名字表（移植 {@code CCSCfgMgr::LoadAiRobotName}）。 */
    public void loadAiRobotName() {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
            .getResourceAsStream(AiRobotNameCfgConsts.AI_ROBOT_NAME_CFG_PATH)) {
            if (in == null) {
                throw new IllegalStateException(
                    "AI robot name cfg not found on classpath: " + AiRobotNameCfgConsts.AI_ROBOT_NAME_CFG_PATH);
            }
            String contents = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            aiRobotNames.clear();
            aiRobotNameCheck.clear();
            String[] parts = contents.split(AiRobotNameCfgConsts.NAME_SEPARATOR);
            for (String part : parts) {
                aiRobotNames.add(part);
                aiRobotNameCheck.add(part);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load AI robot name cfg", e);
        }
        if (aiRobotNameCheck.size() <= AiRobotNameCfgConsts.MIN_DISTINCT_NAMES_WARNING) {
            LOGGER.error("LoadAiRobotName suspicious: only {} distinct names (total {}) from {}",
                aiRobotNameCheck.size(), aiRobotNames.size(), AiRobotNameCfgConsts.AI_ROBOT_NAME_CFG_PATH);
        }
        LOGGER.info("LoadAiRobotName Success! names={} distinct={}", aiRobotNames.size(), aiRobotNameCheck.size());
    }

    /** 加载可选头像表（移植 {@code CCSCfgMgr::LoadHeadSelect}）。 */
    public void loadHeadSelect() {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
            .getResourceAsStream(AiRobotNameCfgConsts.HEAD_SELECT_CFG_PATH)) {
            if (in == null) {
                throw new IllegalStateException(
                    "HeadSelect cfg not found on classpath: " + AiRobotNameCfgConsts.HEAD_SELECT_CFG_PATH);
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(in);
            doc.getDocumentElement().normalize();
            heroHeadIds.clear();
            NodeList infoNodes = doc.getElementsByTagName("info");
            for (int i = 0; i < infoNodes.getLength(); i++) {
                if (!(infoNodes.item(i) instanceof Element info)) {
                    continue;
                }
                NodeList atlasNodes = info.getElementsByTagName("Atlas_Num");
                if (atlasNodes.getLength() == 0) {
                    continue;
                }
                heroHeadIds.add(Integer.parseInt(atlasNodes.item(0).getTextContent().trim()));
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load HeadSelect cfg", e);
        }
        LOGGER.info("LoadHeadSelect Success! heads={}", heroHeadIds.size());
    }

    /**
     * 判断名字是否属于 AI 名字表（创角昵称冲突校验用，对齐 {@code GetAiRobotNameMapForCheck}）。
     *
     * @param nickname 待校验昵称
     * @return 命中 AI 名字表时返回 true
     */
    public boolean containsAiRobotName(String nickname) {
        return aiRobotNameCheck.contains(nickname);
    }

    public List<String> getAiRobotNames() {
        return aiRobotNames;
    }

    public Set<String> getAiRobotNameCheck() {
        return aiRobotNameCheck;
    }

    public List<Integer> getHeroHeadIds() {
        return heroHeadIds;
    }
}

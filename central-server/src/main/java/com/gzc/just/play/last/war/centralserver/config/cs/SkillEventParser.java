package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;

/**
 * 技能事件串解析器（移植 C++ SpilitEventStr / DoEventStr，CSCfgMgr.cpp:1776-1830）。
 *
 * 语法（只有一层括号）：
 * - 单项：20025
 * - 带延迟：20025:1000
 * - 多项：20025:1000;20030:1000
 * - 依赖：20025:1000(20026:0,20017:500) —— 括号内子项并列写入后续槽位，
 *   并把它们的 id 登记进父项的 dependedArr。
 *
 * 写入规则与 C++ 一致：只在目标槽 skillEffectID 为 0 时写入，容量 16，超出即停止。
 */
public final class SkillEventParser {

    private SkillEventParser() {
    }

    /** 解析事件串并填充目标数组（数组长度应为 16） */
    public static void parse(String text, SNextSkillEffectCfg[] target) {
        if (text == null || text.isBlank() || target == null) {
            return;
        }
        for (String raw : text.split(";")) {
            String token = raw.trim();
            if (token.isEmpty()) {
                continue;
            }
            int open = token.indexOf('(');
            if (open < 0) {
                write(target, parseSingle(token), null);
                continue;
            }
            int close = token.lastIndexOf(')');
            String head = token.substring(0, open).trim();
            String inner = close > open ? token.substring(open + 1, close).trim() : "";
            List<int[]> children = new ArrayList<>();
            if (!inner.isEmpty()) {
                for (String childToken : inner.split(",")) {
                    int[] child = parseSingle(childToken.trim());
                    if (child != null) {
                        children.add(child);
                    }
                }
            }
            write(target, parseSingle(head), children);
        }
    }

    /** 解析形如 20025:1000 的单项，返回 {id, delay}；非法返回 null */
    private static int[] parseSingle(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        String[] parts = token.split(":");
        int id = toInt(parts[0], 0);
        if (id == 0) {
            return null;
        }
        int delay = parts.length > 1 ? toInt(parts[1], 0) : 0;
        return new int[]{id, delay};
    }

    /** 写入父项与其子项（子项 id 进入父项的 dependedArr） */
    private static void write(SNextSkillEffectCfg[] target, int[] head, List<int[]> children) {
        int slot = nextFreeSlot(target, 0);
        if (head != null && slot >= 0) {
            target[slot].skillEffectID = head[0];
            target[slot].delay = head[1];
        }
        if (children == null || slot < 0) {
            return;
        }
        int dependIndex = 0;
        for (int[] child : children) {
            int childSlot = nextFreeSlot(target, slot + 1);
            if (childSlot < 0) {
                break;
            }
            target[childSlot].skillEffectID = child[0];
            target[childSlot].delay = child[1];
            if (dependIndex < target[slot].dependedArr.length) {
                target[slot].dependedArr[dependIndex++] = child[0];
            }
        }
    }

    private static int nextFreeSlot(SNextSkillEffectCfg[] target, int from) {
        for (int i = Math.max(0, from); i < target.length; i++) {
            if (target[i] != null && target[i].skillEffectID == 0) {
                return i;
            }
        }
        return -1;
    }

    private static int toInt(String text, int defaultValue) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** 解析加算/乘算列表：1:500;2:300 → 下标对齐的两组数组 */
    public static void parseRateList(String text, int[] cateArr, int[] valueArr) {
        if (text == null || text.isBlank()) {
            return;
        }
        int index = 0;
        for (String raw : text.split(";")) {
            String token = raw.trim();
            if (token.isEmpty() || "0".equals(token)) {
                continue;
            }
            String[] parts = token.split(":");
            if (parts.length < 2 || index >= cateArr.length) {
                continue;
            }
            cateArr[index] = toInt(parts[0], 0);
            valueArr[index] = toInt(parts[1], 0);
            index++;
        }
    }
}

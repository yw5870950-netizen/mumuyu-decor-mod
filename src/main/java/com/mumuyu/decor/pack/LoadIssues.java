package com.mumuyu.decor.pack;

import java.util.ArrayList;
import java.util.List;

/** 装饰包加载失败的结构化报告，供客户端标题页弹窗展示。 */
public final class LoadIssues {
    private LoadIssues() {}

    public enum Kind {
        MISSING_ID, MISSING_MODEL, MODEL_FILE_MISSING, JSON_PARSE,
        COOK_FAILED, TEXTURE_MISSING, NOT_COOKED, UNKNOWN
    }

    public static final class Issue {
        public final String packId;
        public final String blockId;   // 可能为空
        public final Kind kind;
        public final String detail;

        Issue(String packId, String blockId, Kind kind, String detail) {
            this.packId = packId; this.blockId = blockId; this.kind = kind; this.detail = detail;
        }

        public String reason() {
            switch (kind) {
                case MISSING_ID: return "缺少方块 id";
                case MISSING_MODEL: return "缺少 model 字段";
                case MODEL_FILE_MISSING: return "模型文件缺失";
                case JSON_PARSE: return "描述文件解析失败";
                case COOK_FAILED: return "烘焙失败";
                case TEXTURE_MISSING: return "贴图缺失";
                case NOT_COOKED: return "未成功加载";
                default: return "未知/无法解析";
            }
        }
    }

    private static final List<Issue> ISSUES = new ArrayList<>();

    public static List<Issue> issues() { return ISSUES; }
    public static boolean isEmpty() { return ISSUES.isEmpty(); }
    public static void clear() { ISSUES.clear(); }

    /** 扫描 + 烘焙结束后调用，把 packs 里的错误汇总成结构化条目。 */
    public static void collect(List<DecorPack> packs) {
        clear();
        for (DecorPack pack : packs) {
            for (String err : pack.errors) ISSUES.add(classify(pack.manifest.id, err));
            for (BlockDefinition def : pack.blocks) {
                if (!def.cooked) ISSUES.add(new Issue(pack.manifest.id, def.id, Kind.NOT_COOKED, "注册时跳过（cook 未成功）"));
            }
        }
    }

    private static Issue classify(String packId, String err) {
        String lower = err.toLowerCase();
        Kind kind;
        if (lower.contains("找不到贴图") || lower.contains("贴图")) kind = Kind.TEXTURE_MISSING;
        else if (lower.contains("cook 失败") || lower.contains("cook失败")) kind = Kind.COOK_FAILED;
        else if (lower.contains("缺少 id") || lower.contains("缺少id")) kind = Kind.MISSING_ID;
        else if (lower.contains("缺少 model") || lower.contains("缺少model")) kind = Kind.MISSING_MODEL;
        else if (lower.contains("模型文件缺失")) kind = Kind.MODEL_FILE_MISSING;
        else if (lower.contains("解析失败")) kind = Kind.JSON_PARSE;
        else kind = Kind.UNKNOWN;
        return new Issue(packId, extractBlockId(err), kind, err);
    }

    /** 尽量从错误文案里提取方块 id（<id> 或开头的合法 id）。 */
    private static String extractBlockId(String err) {
        int a = err.indexOf('<'), b = err.indexOf('>');
        if (a >= 0 && b > a) return err.substring(a + 1, b);
        String[] parts = err.split(" ", 2);
        String head = parts[0];
        return head.matches("[a-zA-Z0-9_.-]+") ? head : null;
    }
}

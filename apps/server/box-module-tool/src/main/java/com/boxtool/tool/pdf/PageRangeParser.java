package com.boxtool.tool.pdf;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;

import java.util.ArrayList;
import java.util.List;

/**
 * 页码范围解析器，支持 {@code 1-3,5} 形式。
 */
public final class PageRangeParser {

    private static final String HINT = "页码格式如 1-3,5";

    private PageRangeParser() {
    }

    /**
     * 解析页码范围。
     *
     * @param ranges     页码范围表达式
     * @param totalPages 文档总页数
     * @return 每段为 [起始页, 结束页]（均从 1 开始、包含端点）
     */
    public static List<int[]> parse(String ranges, int totalPages) {
        if (ranges == null || ranges.isBlank()) {
            throw new ServiceException(ErrorCode.PAGE_RANGE_INVALID, "请填写页码范围，" + HINT);
        }
        List<int[]> groups = new ArrayList<>();
        for (String token : ranges.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                groups.add(parseToken(trimmed, totalPages));
            }
        }
        if (groups.isEmpty()) {
            throw new ServiceException(ErrorCode.PAGE_RANGE_INVALID, "请填写页码范围，" + HINT);
        }
        return groups;
    }

    /**
     * 解析单段页码。
     *
     * @param token      形如 {@code 3} 或 {@code 1-3}
     * @param totalPages 文档总页数
     * @return [起始页, 结束页]
     */
    private static int[] parseToken(String token, int totalPages) {
        int dashIndex = token.indexOf('-');
        int from;
        int to;
        try {
            if (dashIndex < 0) {
                from = Integer.parseInt(token);
                to = from;
            } else {
                from = Integer.parseInt(token.substring(0, dashIndex).trim());
                to = Integer.parseInt(token.substring(dashIndex + 1).trim());
            }
        } catch (NumberFormatException ex) {
            throw new ServiceException(ErrorCode.PAGE_RANGE_INVALID, "页码格式不正确：" + token);
        }
        if (from < 1 || to > totalPages || from > to) {
            throw new ServiceException(ErrorCode.PAGE_RANGE_INVALID,
                    "页码超出范围：" + token + "，当前文档共 " + totalPages + " 页");
        }
        return new int[]{from, to};
    }
}

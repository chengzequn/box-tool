package com.boxtool.tool.catalog;

import java.util.List;

/**
 * 工具定义，前端首页宫格、分类菜单与路由均由它驱动。
 *
 * @param code         工具编码，与后端能力一一对应
 * @param name         展示名称
 * @param categoryCode 分类编码
 * @param categoryName 分类名称
 * @param description  一句话说明
 * @param icon         Element Plus 图标名
 * @param path         前端路由地址，未上线工具可为空
 * @param status       上线状态
 * @param platforms    支持的端（web / desktop / mobile）
 */
public record ToolDefinition(String code,
                             String name,
                             String categoryCode,
                             String categoryName,
                             String description,
                             String icon,
                             String path,
                             ToolStatus status,
                             List<String> platforms) {
}

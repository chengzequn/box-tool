package com.boxtool.tool.catalog;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 工具注册表：新增工具时只需在此登记一条 {@link ToolDefinition} 并实现对应接口，
 * 前端首页与分类菜单会自动出现入口。
 */
@Component
public class ToolRegistry {

    private static final List<String> ALL_PLATFORMS = List.of("web", "desktop", "mobile");

    private static final List<String> DESKTOP_PLATFORMS = List.of("web", "desktop");

    private static final String CATEGORY_NETWORK = "network";

    private static final String CATEGORY_FILE = "file";

    private static final String CATEGORY_IMAGE = "image";

    private static final String CATEGORY_VIDEO = "video";

    private static final String CATEGORY_SYSTEM = "system";

    private static final String CATEGORY_NETWORK_NAME = "网络维护";

    private static final String CATEGORY_FILE_NAME = "文件转换";

    private static final String CATEGORY_IMAGE_NAME = "图片处理";

    private static final String CATEGORY_VIDEO_NAME = "视频处理";

    private static final String CATEGORY_SYSTEM_NAME = "系统维护";

    private final List<ToolDefinition> tools = List.of(
            new ToolDefinition(ToolCodes.IMAGE_TO_PDF, "图片转 PDF", CATEGORY_IMAGE, CATEGORY_IMAGE_NAME,
                    "多张图片合并导出为一个 PDF，支持页尺寸、方向、边距与适应方式",
                    "Picture", "/tools/image-to-pdf", ToolStatus.ENABLED, ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.IMAGE_COMPRESS, "图片压缩", CATEGORY_IMAGE, CATEGORY_IMAGE_NAME,
                    "在保证画质的前提下压缩图片体积", "Crop", "/tools/image-compress", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.IMAGE_RESIZE, "图片尺寸调整", CATEGORY_IMAGE, CATEGORY_IMAGE_NAME,
                    "批量修改图片分辨率与尺寸", "ScaleToOriginal", "/tools/image-resize", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.IMAGE_WATERMARK, "图片加水印", CATEGORY_IMAGE, CATEGORY_IMAGE_NAME,
                    "为图片批量添加铺满整图的文字水印", "Brush", "/tools/image-watermark", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.PDF_MERGE, "PDF 合并", CATEGORY_FILE, CATEGORY_FILE_NAME,
                    "多个 PDF 按顺序合并为一个文件", "DocumentCopy", "/tools/pdf-merge", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.PDF_SPLIT, "PDF 拆分", CATEGORY_FILE, CATEGORY_FILE_NAME,
                    "按页或按段落拆分 PDF 文件", "Document", "/tools/pdf-split", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.PDF_TO_IMAGE, "PDF 转图片", CATEGORY_FILE, CATEGORY_FILE_NAME,
                    "将 PDF 每页导出为图片", "PictureFilled", "/tools/pdf-to-image", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.VIDEO_TRANSCODE, "视频转码", CATEGORY_VIDEO, CATEGORY_VIDEO_NAME,
                    "常见视频格式互转，支持压缩体积", "VideoCamera", null, ToolStatus.COMING_SOON, ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.VIDEO_TO_GIF, "视频转 GIF", CATEGORY_VIDEO, CATEGORY_VIDEO_NAME,
                    "截取视频片段生成 GIF 动图", "Film", null, ToolStatus.COMING_SOON, ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.PORT_CHECK, "端口检测", CATEGORY_NETWORK, CATEGORY_NETWORK_NAME,
                    "检测目标主机端口是否开放并给出连通性结论", "Connection", "/tools/port-check",
                    ToolStatus.ENABLED, ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.DNS_LOOKUP, "DNS 查询", CATEGORY_NETWORK, CATEGORY_NETWORK_NAME,
                    "查询域名解析记录与响应耗时", "Position", "/tools/dns-lookup", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.HTTP_PROBE, "HTTP 探测", CATEGORY_NETWORK, CATEGORY_NETWORK_NAME,
                    "探测站点状态码、重定向链与响应头", "Monitor", "/tools/http-probe", ToolStatus.ENABLED,
                    ALL_PLATFORMS),
            new ToolDefinition(ToolCodes.BROWSER_EXT_TRUST, "浏览器插件信任", CATEGORY_SYSTEM, CATEGORY_SYSTEM_NAME,
                    "把扩展 ID 写入 Chrome / Edge 组策略白名单，解除解压版扩展被停用的问题", "Key",
                    "/tools/browser-ext-trust", ToolStatus.ENABLED, DESKTOP_PLATFORMS)
    );

    /**
     * 获取全部工具定义。
     *
     * @return 工具定义列表
     */
    public List<ToolDefinition> listTools() {
        return tools;
    }

    /**
     * 按编码查询工具定义。
     *
     * @param code 工具编码
     * @return 工具定义
     */
    public Optional<ToolDefinition> find(String code) {
        return tools.stream().filter(tool -> tool.code().equals(code)).findFirst();
    }
}

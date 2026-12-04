package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.framework.auth.AuthService;
import com.boxtool.framework.quota.QuotaService;
import com.boxtool.framework.quota.QuotaSnapshot;
import com.boxtool.tool.catalog.ToolCodes;
import com.boxtool.tool.catalog.ToolDefinition;
import com.boxtool.tool.catalog.ToolRegistry;
import com.boxtool.tool.dto.HealthVO;
import com.boxtool.tool.dto.QuotaVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工具目录、配额与服务可用性接口。
 */
@RestController
@RequestMapping("/app-api/tool")
public class ToolCatalogController {

    private final ToolRegistry toolRegistry;

    private final QuotaService quotaService;

    private final AuthService authService;

    @Value("${spring.application.name:box-server}")
    private String applicationName;

    public ToolCatalogController(ToolRegistry toolRegistry, QuotaService quotaService, AuthService authService) {
        this.toolRegistry = toolRegistry;
        this.quotaService = quotaService;
        this.authService = authService;
    }

    /**
     * 查询工具清单，前端首页宫格与分类菜单由它驱动。
     *
     * @return 工具定义列表
     */
    @GetMapping("/catalog")
    public CommonResult<List<ToolDefinition>> catalog() {
        return CommonResult.success(toolRegistry.listTools());
    }

    /**
     * 查询当前身份在某工具上的剩余次数。
     *
     * @param toolCode 工具编码，默认图片转 PDF
     * @return 配额快照
     */
    @GetMapping("/quota")
    public CommonResult<QuotaVO> quota(@RequestParam(name = "toolCode", defaultValue = ToolCodes.IMAGE_TO_PDF)
                                       String toolCode) {
        QuotaSnapshot snapshot = quotaService.snapshot(authService.currentUser(), toolCode);
        return CommonResult.success(new QuotaVO(snapshot.dailyLimit(), snapshot.used(), snapshot.remain(),
                snapshot.resetAt().toString()));
    }

    /**
     * 服务可用性探测，供桌面端决定是否回落到服务端通道。
     *
     * @return 服务状态
     */
    @GetMapping("/health")
    public CommonResult<HealthVO> health() {
        return CommonResult.success(new HealthVO("UP", applicationName, LocalDateTime.now().toString()));
    }
}

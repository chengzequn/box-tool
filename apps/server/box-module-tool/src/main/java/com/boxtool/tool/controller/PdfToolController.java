package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.framework.auth.AuthService;
import com.boxtool.tool.pdf.PdfMergeOptions;
import com.boxtool.tool.pdf.PdfSplitOptions;
import com.boxtool.tool.pdf.PdfToImageOptions;
import com.boxtool.tool.pdf.PdfToolService;
import com.boxtool.tool.support.ToolFileSupport;
import com.boxtool.tool.support.ToolResultVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * PDF 处理接口：合并、拆分、转图片。
 */
@RestController
@RequestMapping("/app-api/tool")
public class PdfToolController {

    private final PdfToolService pdfToolService;

    private final ToolFileSupport toolFileSupport;

    private final AuthService authService;

    public PdfToolController(PdfToolService pdfToolService, ToolFileSupport toolFileSupport,
                             AuthService authService) {
        this.pdfToolService = pdfToolService;
        this.toolFileSupport = toolFileSupport;
        this.authService = authService;
    }

    /**
     * 按顺序合并多个 PDF。
     *
     * @param files   多个 PDF，顺序即合并顺序
     * @param options 参数 JSON，例如 {"fileName":"merged"}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/pdf-merge")
    public CommonResult<ToolResultVO> merge(@RequestParam("files") List<MultipartFile> files,
                                            @RequestParam(name = "options", required = false) String options) {
        PdfMergeOptions parsedOptions = toolFileSupport.parseOptions(options, PdfMergeOptions.class,
                new PdfMergeOptions());
        return CommonResult.success(pdfToolService.merge(files, parsedOptions, authService.currentUser()));
    }

    /**
     * 拆分 PDF。
     *
     * @param files   单个 PDF
     * @param options 参数 JSON，例如 {"mode":"RANGE","ranges":"1-3,5"}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/pdf-split")
    public CommonResult<ToolResultVO> split(@RequestParam("files") List<MultipartFile> files,
                                            @RequestParam(name = "options", required = false) String options) {
        PdfSplitOptions parsedOptions = toolFileSupport.parseOptions(options, PdfSplitOptions.class,
                new PdfSplitOptions());
        return CommonResult.success(pdfToolService.split(files, parsedOptions, authService.currentUser()));
    }

    /**
     * 将 PDF 每页转为图片。
     *
     * @param files   单个 PDF
     * @param options 参数 JSON，例如 {"dpi":150,"format":"PNG"}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/pdf-to-image")
    public CommonResult<ToolResultVO> toImages(@RequestParam("files") List<MultipartFile> files,
                                               @RequestParam(name = "options", required = false) String options) {
        PdfToImageOptions parsedOptions = toolFileSupport.parseOptions(options, PdfToImageOptions.class,
                new PdfToImageOptions());
        return CommonResult.success(pdfToolService.toImages(files, parsedOptions, authService.currentUser()));
    }
}

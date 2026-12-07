package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.framework.auth.AuthService;
import com.boxtool.tool.image.ImageCompressOptions;
import com.boxtool.tool.image.ImageResizeOptions;
import com.boxtool.tool.image.ImageToolService;
import com.boxtool.tool.image.ImageWatermarkOptions;
import com.boxtool.tool.support.ToolFileSupport;
import com.boxtool.tool.support.ToolResultVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 图片处理接口：压缩、尺寸调整、加水印。
 */
@RestController
@RequestMapping("/app-api/tool")
public class ImageToolController {

    private final ImageToolService imageToolService;

    private final ToolFileSupport toolFileSupport;

    private final AuthService authService;

    public ImageToolController(ImageToolService imageToolService, ToolFileSupport toolFileSupport,
                               AuthService authService) {
        this.imageToolService = imageToolService;
        this.toolFileSupport = toolFileSupport;
        this.authService = authService;
    }

    /**
     * 压缩图片。
     *
     * @param files   图片文件，支持多张
     * @param options 参数 JSON，例如 {"quality":80,"format":"AUTO"}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/image-compress")
    public CommonResult<ToolResultVO> compress(@RequestParam("files") List<MultipartFile> files,
                                               @RequestParam(name = "options", required = false) String options) {
        ImageCompressOptions parsedOptions = toolFileSupport.parseOptions(options, ImageCompressOptions.class,
                new ImageCompressOptions());
        return CommonResult.success(imageToolService.compress(files, parsedOptions, authService.currentUser()));
    }

    /**
     * 调整图片尺寸。
     *
     * @param files   图片文件，支持多张
     * @param options 参数 JSON，例如 {"width":1280,"height":0,"keepRatio":true}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/image-resize")
    public CommonResult<ToolResultVO> resize(@RequestParam("files") List<MultipartFile> files,
                                             @RequestParam(name = "options", required = false) String options) {
        ImageResizeOptions parsedOptions = toolFileSupport.parseOptions(options, ImageResizeOptions.class,
                new ImageResizeOptions());
        return CommonResult.success(imageToolService.resize(files, parsedOptions, authService.currentUser()));
    }

    /**
     * 为图片添加文字水印。
     *
     * @param files   图片文件，支持多张
     * @param options 参数 JSON，例如 {"text":"样张","mode":"TILE","fontSizePercent":5,"angle":30}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/image-watermark")
    public CommonResult<ToolResultVO> watermark(@RequestParam("files") List<MultipartFile> files,
                                                @RequestParam(name = "options", required = false) String options) {
        ImageWatermarkOptions parsedOptions = toolFileSupport.parseOptions(options, ImageWatermarkOptions.class,
                new ImageWatermarkOptions());
        return CommonResult.success(imageToolService.watermark(files, parsedOptions, authService.currentUser()));
    }
}

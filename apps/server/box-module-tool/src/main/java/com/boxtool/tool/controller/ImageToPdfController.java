package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.framework.auth.AuthService;
import com.boxtool.tool.dto.ImageToPdfResultVO;
import com.boxtool.tool.imagepdf.ImagePdfOptions;
import com.boxtool.tool.service.ImageToPdfService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 图片转 PDF 接口。
 */
@Slf4j
@RestController
@RequestMapping("/app-api/tool")
public class ImageToPdfController {

    private final ImageToPdfService imageToPdfService;

    private final AuthService authService;

    private final ObjectMapper objectMapper;

    public ImageToPdfController(ImageToPdfService imageToPdfService, AuthService authService,
                                ObjectMapper objectMapper) {
        this.imageToPdfService = imageToPdfService;
        this.authService = authService;
        this.objectMapper = objectMapper;
    }

    /**
     * 将多张图片合并转换为 PDF。
     *
     * @param files   图片文件，顺序即 PDF 页顺序
     * @param options 页面参数 JSON，例如 {"pageSize":"A4","orientation":"AUTO","marginMm":10,"fit":"CONTAIN"}
     * @return 转换结果，含下载地址与剩余次数
     */
    @PostMapping("/image-to-pdf")
    public CommonResult<ImageToPdfResultVO> imageToPdf(@RequestParam("files") List<MultipartFile> files,
                                                       @RequestParam(name = "options", required = false)
                                                       String options) {
        ImagePdfOptions parsedOptions = parseOptions(options);
        return CommonResult.success(imageToPdfService.convert(files, parsedOptions, authService.currentUser()));
    }

    /**
     * 解析页面参数，非法 JSON 直接返回参数错误。
     *
     * @param options 参数 JSON，允许为空
     * @return 页面参数
     */
    private ImagePdfOptions parseOptions(String options) {
        if (options == null || options.isBlank()) {
            return new ImagePdfOptions();
        }
        try {
            return objectMapper.readValue(options, ImagePdfOptions.class);
        } catch (JsonProcessingException ex) {
            log.warn("解析图片转 PDF 参数失败 options:{}", options);
            throw new ServiceException(ErrorCode.BAD_REQUEST, "转换参数格式不正确");
        }
    }
}

package com.boxtool.tool.controller;

import com.boxtool.framework.file.FileStorageService;
import com.boxtool.framework.file.StoredFileResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 转换产物下载接口。
 */
@RestController
@RequestMapping("/app-api/tool")
public class ToolDownloadController {

    private final FileStorageService fileStorageService;

    public ToolDownloadController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * 按令牌下载生成的文件。
     *
     * @param token 下载令牌
     * @return 文件流，令牌失效时返回统一错误结构
     */
    @GetMapping("/download/{token}")
    public ResponseEntity<Resource> download(@PathVariable("token") String token) {
        StoredFileResource storedFile = fileStorageService.load(token);
        ContentDisposition contentDisposition = ContentDisposition.attachment()
                .filename(storedFile.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .contentType(MediaType.parseMediaType(storedFile.contentType()))
                .contentLength(storedFile.size())
                .body(new FileSystemResource(storedFile.path()));
    }
}

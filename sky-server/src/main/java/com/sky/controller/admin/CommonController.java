package com.sky.controller.admin;

import com.sky.constant.MessageConstant;
import com.sky.exception.BaseException;
import com.sky.result.Result;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * 通用接口：图片上传改为本地磁盘存储，替代阿里云 OSS
 */
@RestController
@RequestMapping("/admin/common")
@Api(tags = "通用接口")
@Slf4j
public class CommonController {

    @Value("${sky.upload.dir:./uploads}")
    private String uploadDir;

    @PostMapping("/upload")
    @ApiOperation("文件上传（本地存储）")
    public Result<String> upload(MultipartFile file) {
        log.info("文件上传：{}", file == null ? null : file.getOriginalFilename());
        if (file == null || file.isEmpty()) {
            throw new BaseException(MessageConstant.UPLOAD_FAILED);
        }
        String originalFilename = file.getOriginalFilename();
        String extension = ".bin";
        if (StringUtils.hasText(originalFilename) && originalFilename.lastIndexOf('.') >= 0) {
            String ext = originalFilename.substring(originalFilename.lastIndexOf('.')).toLowerCase();
            if (ext.matches("\\.[a-z0-9]{1,10}")) {
                extension = ext;
            }
        }
        String objectName = UUID.randomUUID().toString().replace("-", "") + extension;
        try {
            Path dir = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path target = dir.resolve(objectName).normalize();
            if (!target.startsWith(dir)) {
                throw new BaseException(MessageConstant.UPLOAD_FAILED);
            }
            file.transferTo(target.toFile());
            return Result.success("/uploads/" + objectName);
        } catch (IOException e) {
            log.error("文件上传失败：{}", e.getMessage());
            return Result.error(MessageConstant.UPLOAD_FAILED);
        }
    }
}

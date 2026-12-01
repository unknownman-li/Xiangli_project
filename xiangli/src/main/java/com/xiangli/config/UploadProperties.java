package com.xiangli.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 图片上传目录配置。
 * 不再硬编码到某台机器的 Nginx 目录，默认放在模块目录下的 upload/imgs。
 */
@Data
@Component
@ConfigurationProperties(prefix = "xiangli.upload")
public class UploadProperties {

    /** 图片存储根目录，支持相对路径（相对于启动工作目录）或绝对路径 */
    private String dir = "./upload/imgs";

    public Path root() {
        return Paths.get(dir).toAbsolutePath().normalize();
    }

    /**
     * 供 Spring 静态资源映射使用。
     * 必须保证目录已存在且以 "/" 结尾，否则 ResourceHttpRequestHandler 会拼错路径。
     */
    public String resourceLocation() {
        Path root = root();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建图片上传目录：" + root, e);
        }
        String uri = root.toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }
}

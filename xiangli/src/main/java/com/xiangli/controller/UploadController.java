package com.xiangli.controller;

import cn.hutool.core.util.StrUtil;
import com.xiangli.config.UploadProperties;
import com.xiangli.dto.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {

    private static final List<String> ALLOWED_SUFFIX =
            Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "bmp");

    @Resource
    private UploadProperties uploadProperties;

    /**
     * 笔记配图，存到 /blogs/{d1}/{d2}/{uuid}.{后缀}
     */
    @PostMapping("blog")
    public Result uploadBlogImage(@RequestParam("file") MultipartFile image) {
        return store(image, "blogs");
    }

    /**
     * 用户头像，存到 /avatars/{d1}/{d2}/{uuid}.{后缀}
     */
    @PostMapping("avatar")
    public Result uploadAvatar(@RequestParam("file") MultipartFile image) {
        return store(image, "avatars");
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        Path root = uploadProperties.root();
        Path target = root.resolve(filename.replaceFirst("^/+", "")).normalize();
        if (!target.startsWith(root) || Files.isDirectory(target)) {
            return Result.fail("错误的文件名称");
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new RuntimeException("文件删除失败", e);
        }
        return Result.ok();
    }

    /**
     * 校验 + 落盘，返回可直接用于 <img src> 的相对路径
     */
    private Result store(MultipartFile image, String prefix) {
        if (image == null || image.isEmpty()) {
            return Result.fail("文件为空");
        }
        String originalFilename = image.getOriginalFilename();
        if (StrUtil.isBlank(originalFilename)) {
            return Result.fail("文件名为空");
        }
        String suffix = StrUtil.subAfter(originalFilename, ".", true).toLowerCase();
        if (!ALLOWED_SUFFIX.contains(suffix)) {
            return Result.fail("只支持 jpg / png / gif / webp 图片");
        }
        String fileName = createNewFileName(suffix, prefix);
        Path root = uploadProperties.root();
        Path target = root.resolve(fileName.replaceFirst("^/+", "")).normalize();
        // 防目录穿越：最终路径必须落在上传根目录内
        if (!target.startsWith(root)) {
            return Result.fail("非法的文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            image.transferTo(target.toFile());
            log.debug("文件上传成功，{}", target);
            return Result.ok(fileName);
        } catch (IOException e) {
            throw new RuntimeException("文件上传失败", e);
        }
    }

    /**
     * 用 uuid 的哈希散列到两级子目录，避免单目录文件过多
     */
    private String createNewFileName(String suffix, String prefix) {
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;
        return StrUtil.format("/{}/{}/{}/{}.{}", prefix, d1, d2, name, suffix);
    }
}

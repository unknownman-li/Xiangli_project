package com.xiangli.config;

import com.xiangli.utils.LoginIntercepter;
import com.xiangli.utils.RefreshTokenInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.annotation.Resource;

@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private UploadProperties uploadProperties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // token刷新拦截器 order=0 优先执行！
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate))
                .addPathPatterns("/**")
                .order(0);

        // 登录拦截器
        registry.addInterceptor(new LoginIntercepter())
                .excludePathPatterns(
                        "/user/code",
                        "/user/login",
                        "/blog/hot",
                        // 单条笔记详情允许游客浏览（/blog/of/**、/blog/likes/** 仍需登录）
                        "/blog/*",
                        "/shop/**",
                        "/voucher/**",
                        "/upload/**",
                        "/shop-type/**",
                        "/imgs/**",
                        // 静态资源 404 会转发到 /error，不排除会变成 401，掩盖真实状态码
                        "/error"
                ).order(1);
    }

    /**
     * 把上传目录挂到 /imgs/**，前端用 <img src="/imgs/blogs/x/y/z.png"> 直接取图。
     * 开发期不必额外起 Nginx，生产期 Nginx 也可以直接指向同一个目录。
     * <p>
     * 第二个 location 是随代码分发的种子资源（分类图标等）：上传目录里没有的文件
     * 会回落到 classpath，这样新克隆的仓库不用手工补图也能正常显示。
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/imgs/**")
                .addResourceLocations(uploadProperties.resourceLocation())
                .addResourceLocations("classpath:/static/imgs/");
    }

    /**
     * 允许前端开发服务器直连（Vite 默认 5173）。
     * 生产环境走 Nginx 同源代理，不依赖这段配置。
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("http://localhost:5173", "http://127.0.0.1:5173")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}

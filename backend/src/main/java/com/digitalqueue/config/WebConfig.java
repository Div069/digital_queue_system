package com.digitalqueue.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@Profile("local")
public class WebConfig implements WebMvcConfigurer {

    /** Screens of the single-page UI. app.js reads the path and draws the matching one. */
    static final String[] UI_ROUTES = {
        "/", "/setup", "/setup/*", "/dashboard", "/dashboard/*", "/b/*", "/b/*/tv", "/b/*/ticket/*",
        // From before businesses had their own pages; app.js sends these to the demo business.
        "/join", "/token/*", "/staff", "/tv", "/admin"
    };

    private final ApiRequestLoggingInterceptor apiRequestLoggingInterceptor;

    public WebConfig(ApiRequestLoggingInterceptor apiRequestLoggingInterceptor) {
        this.apiRequestLoggingInterceptor = apiRequestLoggingInterceptor;
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String route : UI_ROUTES) {
            registry.addViewController(route).setViewName("forward:/ui/index.html");
        }
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiRequestLoggingInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String path = request.getRequestURI();
                if (path != null && path.startsWith("/ui/")) {
                    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
                    response.setHeader("Pragma", "no-cache");
                }
                return true;
            }
        });
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(
                        "http://127.0.0.1:3000",
                        "http://localhost:3000")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("*")
                .allowCredentials(true);
    }
}
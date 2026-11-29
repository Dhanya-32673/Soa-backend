package com.klu.config;

import com.klu.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class RestTemplateConfig {

    private final JwtUtil jwtUtil;

    public RestTemplateConfig(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Bean
    @LoadBalanced
    @ConditionalOnMissingBean
    public RestTemplate restTemplate() {
        RestTemplate restTemplate = new RestTemplate();

        // Forward caller's JWT token to downstream services, or attach internal token for scheduler jobs
        restTemplate.getInterceptors().add((request, body, execution) -> {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            String authHeader = null;
            if (attributes != null) {
                HttpServletRequest currentRequest = attributes.getRequest();
                authHeader = currentRequest.getHeader("Authorization");
            }
            if (authHeader != null && !authHeader.isEmpty()) {
                request.getHeaders().add("Authorization", authHeader);
            } else {
                request.getHeaders().add("Authorization", "Bearer " + jwtUtil.generateInternalServiceToken());
            }
            return execution.execute(request, body);
        });

        return restTemplate;
    }
}

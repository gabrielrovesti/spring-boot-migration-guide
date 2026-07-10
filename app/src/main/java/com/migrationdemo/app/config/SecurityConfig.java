package com.migrationdemo.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    // Spring Security 5.x style: chained DSL, antMatchers(), authorizeRequests().
    // authorizeRequests() still compiles (deprecated) on Spring Boot 3.x and is
    // removed entirely on Spring Boot 4.x — see docs/spring-boot-2-to-3.md and
    // docs/spring-boot-3-to-4.md for what changes and why.
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf().disable()
            .authorizeRequests()
                .antMatchers("/api/**").authenticated()
                .anyRequest().permitAll();
        return http.build();
    }
}

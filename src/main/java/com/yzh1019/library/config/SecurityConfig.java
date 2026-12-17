package com.yzh1019.library.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(JdbcTemplate jdbc) {
        return username -> jdbc.query(
                "SELECT username, password_hash FROM users WHERE username = ?",
                (rs, row) -> User.withUsername(rs.getString("username"))
                        .password(rs.getString("password_hash")).roles("USER").build(), username)
                .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
        var apiMatcher = new AntPathRequestMatcher("/api/**");
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login.html", "/register.html", "/css/**", "/js/**", "/webjars/**",
                        "/favicon.svg", "/error", "/api/auth/csrf", "/api/auth/register", "/api/auth/login").permitAll()
                .anyRequest().authenticated());
        http.formLogin(form -> form.loginPage("/login.html").loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, authentication) -> write(mapper, response, 200,
                        Map.of("username", authentication.getName())))
                .failureHandler((request, response, exception) -> write(mapper, response, 401,
                        Map.of("message", "用户名或密码不正确"))));
        http.logout(logout -> logout.logoutUrl("/api/auth/logout")
                .invalidateHttpSession(true).deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> write(mapper, response, 200,
                        Map.of("message", "已退出登录"))));
        http.exceptionHandling(errors -> errors
                .defaultAuthenticationEntryPointFor((request, response, exception) ->
                        write(mapper, response, 401, Map.of("message", "请先登录")), apiMatcher)
                .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/login.html"),
                        new AntPathRequestMatcher("/**"))
                .accessDeniedHandler((request, response, exception) ->
                        write(mapper, response, 403, Map.of("message", "请求校验失败，请刷新页面后重试"))));
        http.requestCache(cache -> cache.disable());
        // Keep CSRF enabled; the static HTML client obtains a session token from /api/auth/csrf.
        http.headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; font-src 'self'; connect-src 'self'; "
                        + "object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'")));
        return http.build();
    }

    private static void write(ObjectMapper mapper, HttpServletResponse response, int status, Object body)
            throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getWriter(), body);
    }
}

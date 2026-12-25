package cn.shanjian;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService users(JdbcTemplate db) {
        return username -> db.query("SELECT * FROM app_user WHERE username=?", (r,n) ->
            User.withUsername(r.getString("username")).password(r.getString("password_hash"))
                .roles(r.getString("role")).disabled(!r.getBoolean("enabled")).build(), username)
            .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("账号或密码错误"));
    }
    static void json(HttpServletResponse r,int status,String body) throws IOException {
        r.setStatus(status);r.setContentType("application/json;charset=UTF-8");r.getWriter().write(body);
    }
    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a
            .requestMatchers("/", "/index.html", "/app.js", "/style.css", "/favicon.svg", "/api/auth/csrf", "/api/auth/me", "/api/auth/register", "/api/config", "/error").permitAll()
            .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/dishes/**","/api/rankings","/api/media/**").permitAll()
            .requestMatchers("/api/admin/**").hasAnyRole("ADMIN","MANAGER")
            .requestMatchers("/api/merchant/**").hasRole("MERCHANT")
            .anyRequest().authenticated())
            .formLogin(f -> f.loginProcessingUrl("/api/auth/login")
                .successHandler((q,r,a) -> json(r,200,"{\"message\":\"登录成功\"}"))
                .failureHandler((q,r,e) -> json(r,401,"{\"message\":\"账号或密码错误\"}")))
            .logout(l -> l.logoutUrl("/api/auth/logout").logoutSuccessHandler((q,r,a) -> json(r,200,"{\"message\":\"已退出\"}")))
            .exceptionHandling(e -> e.authenticationEntryPoint((q,r,x) -> json(r,401,"{\"message\":\"请先登录\"}"))
                .accessDeniedHandler((q,r,x) -> json(r,403,"{\"message\":\"无权执行此操作，或页面已过期，请刷新\"}")))
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; img-src 'self' blob:; style-src 'self'; script-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'")));
        return http.build();
    }
}

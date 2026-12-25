package com.ebank.creditservice;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
@Configuration class SecurityConfig {
 @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
  var converter=new JwtAuthenticationConverter();
  converter.setJwtGrantedAuthoritiesConverter(jwt -> { Map<String,Object> realm=jwt.getClaimAsMap("realm_access"); Object roles=realm==null?null:realm.get("roles"); return roles instanceof Collection<?> c ? c.stream().map(r->new SimpleGrantedAuthority("ROLE_"+r)).map(a->(org.springframework.security.core.GrantedAuthority)a).toList():List.of(); });
  return http.csrf(c->c.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).authorizeHttpRequests(a->a.requestMatchers("/actuator/health").permitAll() .requestMatchers("/mcp").hasRole("BOT") .requestMatchers("/api/credits/advisor/**").hasRole("CONSEILLER") .requestMatchers("/api/credits","/api/credits/**").hasRole("CLIENT").anyRequest().denyAll()).oauth2ResourceServer(o->o.jwt(j->j.jwtAuthenticationConverter(converter))).build();
 }
}

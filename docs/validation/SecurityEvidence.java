package com.ebank.creditservice;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

public class SecurityEvidence {
    private static final String REF = "CR-00000000-0000-4000-8000-000000000001";
    @Configuration @EnableWebSecurity @EnableWebMvc
    @Import({SecurityConfig.class, CreditController.class, CreditService.class, TelegramLinks.class})
    static class Config {
        @Bean JdbcTemplate database() {
            var ds = new DriverManagerDataSource("jdbc:h2:mem:credits;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
            var db = new JdbcTemplate(ds);
            db.execute("create table credit_request(reference varchar(50) primary key,client_id varchar(100),amount numeric(15,2),duration integer,channel varchar(10),status varchar(12),submitted_at timestamp,decided_at timestamp,reason varchar(1000),advisor_id varchar(100))");
            db.update("insert into credit_request(reference,client_id,amount,duration,channel,status,submitted_at) values(?,?,?,?,?,?,CURRENT_TIMESTAMP)",REF,"client1",15000,12,"TELEGRAM","PENDING");
            return db;
        }
        @Bean ObjectMapper objectMapper() {return new ObjectMapper().findAndRegisterModules();}
        @Bean JwtDecoder decoder() {
            return token -> {
                if(!List.of("client1","client2","conseiller").contains(token)) throw new JwtException("Test identity unknown");
                return Jwt.withTokenValue(token).header("alg","RS256").subject(token)
                    .claim("realm_access",Map.of("roles",List.of(token.equals("conseiller")?"CONSEILLER":"CLIENT"))).build();
            };
        }
    }
    static void verify(MockMvc mvc, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String label, int expected) throws Exception {
        int actual=mvc.perform(req).andReturn().getResponse().getStatus();
        System.out.printf("%s | HTTP %d | expected %d | %s%n",label,actual,expected,actual==expected?"PASS":"FAIL");
        if(actual!=expected) throw new AssertionError(label+": HTTP "+actual);
    }
    public static void main(String[] args) throws Exception {
        try(var ctx=new AnnotationConfigWebApplicationContext()){
            ctx.setServletContext(new MockServletContext());ctx.register(Config.class);ctx.refresh();
            var mvc=MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
            System.out.println("Spring MockMvc / actual CreditController, CreditService, SecurityConfig");
            System.out.println("H2 fixture database / simulated JWT decoder (no Keycloak or Gateway)");
            verify(mvc,get("/api/credits/"+REF).header("Authorization","Bearer client1"),"Client1 GET own credit",200);
            verify(mvc,get("/api/credits/"+REF).header("Authorization","Bearer client2"),"Client2 GET credit of client1",404);
            verify(mvc,get("/api/credits/advisor/dashboard").header("Authorization","Bearer client1"),"Client1 GET advisor dashboard",403);
            verify(mvc,post("/api/credits/advisor/"+REF+"/decision").header("Authorization","Bearer client1").contentType("application/json").content("{\"status\":\"ACCEPTED\",\"reason\":\"test\"}"),"Client1 POST advisor decision",403);
            verify(mvc,get("/api/credits/advisor/dashboard").header("Authorization","Bearer conseiller"),"Advisor GET advisor dashboard",200);
            System.out.println("5/5 HTTP assertions passed");
        }
    }
}

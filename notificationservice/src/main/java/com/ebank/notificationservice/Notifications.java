package com.ebank.notificationservice;
import com.fasterxml.jackson.databind.ObjectMapper;import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.kafka.annotation.KafkaListener;import org.springframework.kafka.config.TopicBuilder;import org.apache.kafka.clients.admin.NewTopic;import org.springframework.context.annotation.Bean;import org.springframework.stereotype.Component;import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.security.oauth2.jwt.Jwt;
@RestController @RequestMapping("/api/notifications") class Notifications {
 private final JdbcTemplate db;private final ObjectMapper json;
 Notifications(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
 @Bean NewTopic decisionTopic(){return TopicBuilder.name("credit.decided").partitions(3).replicas(1).build();}
 @KafkaListener(topics="credit.decided",groupId="credit-notifications-v1") @Transactional public void consume(String raw) throws Exception {var e=json.readTree(raw);var c=e.path("credit");if(!"credit.decided".equals(e.path("type").asText())||!Set.of("ACCEPTED","REFUSED").contains(c.path("status").asText())||!c.hasNonNull("clientId")||!c.hasNonNull("reference")||!c.hasNonNull("reason"))throw new IllegalArgumentException("Événement invalide");db.update("insert into notification(event_id,client_id,reference,status,reason) values(?,?,?,?,?) on conflict(event_id) do nothing",UUID.fromString(e.path("eventId").asText()),c.path("clientId").asText(),c.path("reference").asText(),c.path("status").asText(),c.path("reason").asText());}
 @GetMapping public List<Map<String,Object>> mine(@AuthenticationPrincipal Jwt jwt){return db.query("select * from notification where client_id=? order by created_at desc",(r,n)->Map.of("eventId",r.getObject("event_id"),"reference",r.getString("reference"),"status",r.getString("status"),"reason",r.getString("reason"),"createdAt",r.getTimestamp("created_at").toInstant()),jwt.getSubject());}
}

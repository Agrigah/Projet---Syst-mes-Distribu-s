package com.ebank.creditservice;
import java.util.UUID;import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.kafka.core.KafkaTemplate;import org.springframework.kafka.config.TopicBuilder;import org.apache.kafka.clients.admin.NewTopic;import org.springframework.context.annotation.Bean;import org.springframework.stereotype.Component;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.transaction.annotation.Transactional;
@Component class OutboxPublisher {
 private final JdbcTemplate db;private final KafkaTemplate<String,String> kafka;
 OutboxPublisher(JdbcTemplate db,KafkaTemplate<String,String> kafka){this.db=db;this.kafka=kafka;}
 @Bean NewTopic created(){return TopicBuilder.name("credit.created").partitions(3).replicas(1).build();}
 @Bean NewTopic decided(){return TopicBuilder.name("credit.decided").partitions(3).replicas(1).build();}
 record Event(UUID id,String reference,String topic,String payload){}
 @Scheduled(fixedDelay=2000) @Transactional public void publish() throws Exception {
  var events=db.query("select * from credit_outbox where published_at is null order by created_at limit 20 for update skip locked",(r,n)->new Event(r.getObject("event_id",UUID.class),r.getString("reference"),r.getString("topic"),r.getString("payload")));
  for(var e:events){kafka.send(e.topic(),e.reference(),e.payload()).get(10,TimeUnit.SECONDS);db.update("update credit_outbox set published_at=now() where event_id=?",e.id());}
 }
}

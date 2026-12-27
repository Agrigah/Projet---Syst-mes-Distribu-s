package com.ebank.notificationservice;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.common.TopicPartition;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;

public class KafkaRestartEvidence {
    private static final String TOPIC="credit.decided", GROUP="credit-notifications-v1";
    private static final UUID ID=UUID.fromString("00000000-0000-4000-8000-000000000043");
    private static void check(boolean condition,String message) {
        if(!condition) throw new AssertionError(message);
        System.out.println("PASS | "+message);
    }
    private static KafkaConsumer<String,String> consumer(String bootstrap) {
        var p=new Properties();
        p.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,bootstrap);
        p.put(ConsumerConfig.GROUP_ID_CONFIG,GROUP);
        p.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,"earliest");
        p.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,"false");
        p.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,StringDeserializer.class);
        p.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,StringDeserializer.class);
        var c=new KafkaConsumer<String,String>(p);
        c.subscribe(List.of(TOPIC));
        return c;
    }
    private static void waitAssignment(KafkaConsumer<String,String> c) {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(40);
        while(c.assignment().isEmpty() && System.nanoTime()<deadline)c.poll(Duration.ofMillis(250));
        check(!c.assignment().isEmpty(),"consumer group assigned to real Kafka partition");
    }
    private static void receive(KafkaConsumer<String,String> c,Notifications listener,String event) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(40);
        while(System.nanoTime()<deadline){
            for(var record:c.poll(Duration.ofMillis(500))){
                if(!record.value().equals(event))throw new AssertionError("Unexpected event");
                listener.consume(record.value());
                c.commitSync();
                System.out.println("Kafka delivered event at offset "+record.offset()+"; offset committed");
                return;
            }
        }
        throw new AssertionError("Kafka event not delivered");
    }
    public static void main(String[] args) throws Exception {
        var broker=new EmbeddedKafkaKraftBroker(1,1,TOPIC);
        broker.brokerProperty("auto.create.topics.enable","false");
        try {
            broker.afterPropertiesSet();
            String bootstrap=broker.getBrokersAsString();
            System.out.println("Real Apache Kafka 3.8.1 KRaft test broker: "+bootstrap);
            System.out.println("Actual Notifications.consume + H2 fixture, SQL ON CONFLICT adaptation");
            var db=new NotificationEvidence.H2Compat(new DriverManagerDataSource("jdbc:h2:mem:restart;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","sa",""));
            db.execute("create table notification(event_id uuid primary key,client_id varchar(100),reference varchar(50),status varchar(12),reason varchar(1000),created_at timestamp default CURRENT_TIMESTAMP)");
            var json=new ObjectMapper();
            String event=json.writeValueAsString(Map.of("eventId",ID,"type","credit.decided","credit",Map.of("clientId","client1","reference","CR-RESTART-FIXTURE","status","ACCEPTED","reason","Kafka restart test")));
            System.out.println("Fictitious eventId: "+ID);
            try(var first=consumer(bootstrap)){
                waitAssignment(first);
                first.commitSync();
            }
            try(var admin=Admin.create(Map.of("bootstrap.servers",bootstrap))) {
                var description=admin.describeConsumerGroups(List.of(GROUP)).all().get(15,TimeUnit.SECONDS).get(GROUP);
                check(description.members().isEmpty(),"consumer stopped: 0 active members in group");
            }
            var pp=new Properties();
            pp.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,bootstrap);
            pp.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,StringSerializer.class);
            pp.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,StringSerializer.class);
            pp.put(ProducerConfig.ACKS_CONFIG,"all");
            try(var producer=new KafkaProducer<String,String>(pp)){
                var metadata=producer.send(new ProducerRecord<>(TOPIC,"CR-RESTART-FIXTURE",event)).get(20,TimeUnit.SECONDS);
                System.out.println("Kafka acknowledged credit.decided at offset "+metadata.offset()+" while consumer was stopped");
                check(db.queryForObject("select count(*) from notification where event_id=?",Integer.class,ID)==0,"before restart: 0 notifications persisted");
                try(var restarted=consumer(bootstrap)){
                    var listener=new Notifications(db,json);
                    receive(restarted,listener,event);
                    check(db.queryForObject("select count(*) from notification where event_id=?",Integer.class,ID)==1,"after restart: 1 notification persisted for client1");
                    var duplicate=producer.send(new ProducerRecord<>(TOPIC,"CR-RESTART-FIXTURE",event)).get(20,TimeUnit.SECONDS);
                    System.out.println("Same eventId replayed at Kafka offset "+duplicate.offset());
                    receive(restarted,listener,event);
                    check(db.queryForObject("select count(*) from notification where event_id=?",Integer.class,ID)==1,"after Kafka replay: still exactly 1 notification");
                }
            }
            System.out.println("RESULT: REAL KAFKA RESTART AND REPLAY TEST PASSED");
        } finally {
            broker.destroy();
        }
    }
}

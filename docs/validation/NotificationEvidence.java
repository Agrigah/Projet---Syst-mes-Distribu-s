package com.ebank.notificationservice;

import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

public class NotificationEvidence {
    static class H2Compat extends JdbcTemplate {
        H2Compat(DriverManagerDataSource ds){super(ds);}
        @Override public int update(String sql,Object... args){
            // H2's PostgreSQL mode accepts ON CONFLICT DO NOTHING but not a target.
            // The fixture has a single unique constraint, PRIMARY KEY(event_id).
            if(!sql.endsWith(" on conflict(event_id) do nothing")) throw new AssertionError("Unexpected SQL: "+sql);
            return super.update(sql.replace(" on conflict(event_id) do nothing"," on conflict do nothing"),args);
        }
    }
    public static void main(String[] args) throws Exception {
        var ds=new DriverManagerDataSource("jdbc:h2:mem:notifications;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","sa","");
        var db=new H2Compat(ds);
        db.execute("create table notification(event_id uuid primary key,client_id varchar(100),reference varchar(50),status varchar(12),reason varchar(1000),created_at timestamp default CURRENT_TIMESTAMP)");
        var json=new ObjectMapper();
        var listener=new Notifications(db,json);
        var eventId=UUID.fromString("00000000-0000-4000-8000-000000000042");
        String event=json.writeValueAsString(java.util.Map.of("eventId",eventId,"type","credit.decided","credit",java.util.Map.of("clientId","client1","reference","CR-FIXTURE","status","ACCEPTED","reason","Local test fixture")));
        System.out.println("Actual Notifications.consume / H2 PostgreSQL mode");
        System.out.println("SQL adapter: ON CONFLICT(event_id) DO NOTHING -> ON CONFLICT DO NOTHING");
        System.out.println("No Kafka broker: direct delivery of identical event payload");
        System.out.println("eventId = "+eventId);
        listener.consume(event);
        int first=db.queryForObject("select count(*) from notification where event_id=?",Integer.class,eventId);
        System.out.println("First delivery: persisted rows = "+first);
        listener.consume(event);
        int second=db.queryForObject("select count(*) from notification where event_id=?",Integer.class,eventId);
        System.out.println("Replay same eventId: persisted rows = "+second);
        if(first!=1||second!=1) throw new AssertionError("Expected exactly one row");
        System.out.println("PASS | one persisted notification after local replay");
    }
}

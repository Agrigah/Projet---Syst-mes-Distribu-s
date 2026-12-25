package com.ebank.creditservice;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service public class CreditService {
 private final JdbcTemplate db; private final ObjectMapper json;
 public CreditService(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
 public record Credit(String reference,String clientId,BigDecimal amount,int duration,String channel,String status,Instant submittedAt,Instant decidedAt,String reason,String advisorId){}
 public record Stats(long pending,long accepted,long refused,Double averageHours){}
 private final org.springframework.jdbc.core.RowMapper<Credit> mapper=(r,n)->new Credit(r.getString("reference"),r.getString("client_id"),r.getBigDecimal("amount"),r.getInt("duration"),r.getString("channel"),r.getString("status"),r.getTimestamp("submitted_at").toInstant(),r.getTimestamp("decided_at")==null?null:r.getTimestamp("decided_at").toInstant(),r.getString("reason"),r.getString("advisor_id"));
 @Transactional public Credit create(String client,BigDecimal amount,int duration,String channel,UUID requestId){
  if(amount==null||amount.signum()<=0||amount.compareTo(new BigDecimal("1000000000"))>0||amount.stripTrailingZeros().scale()>2||duration<1||duration>360||requestId==null) throw error(HttpStatus.BAD_REQUEST,"Montant ou durée invalide");
  String ref="CR-"+UUID.randomUUID();
  int inserted=db.update("insert into credit_request(reference,client_id,amount,duration,channel,status,submitted_at,request_id) values(?,?,?,?,?,'PENDING',now(),?) on conflict(client_id,request_id) do nothing",ref,client,amount,duration,channel,requestId);
  Credit c=db.query("select * from credit_request where client_id=? and request_id=?",mapper,client,requestId).getFirst();
  if(c.amount().compareTo(amount)!=0||c.duration()!=duration||!c.channel().equals(channel)) throw error(HttpStatus.CONFLICT,"Identifiant de dépôt déjà utilisé");
  if(inserted==1) event("credit.created",c); return c;
 }
 public List<Credit> mine(String client){return db.query("select * from credit_request where client_id=? order by submitted_at desc",mapper,client);}
 public Credit own(String client,String ref){return db.query("select * from credit_request where client_id=? and reference=?",mapper,client,ref).stream().findFirst().orElseThrow(()->error(HttpStatus.NOT_FOUND,"Demande introuvable"));}
 private static Timestamp start(LocalDate d){return Timestamp.from(d.atStartOfDay(ZoneOffset.UTC).toInstant());}
 private static final LocalDate MIN=LocalDate.of(1970,1,1),MAX=LocalDate.of(9999,1,1);
 public List<Credit> all(LocalDate from,LocalDate to){if(from!=null&&to!=null&&from.isAfter(to))throw error(HttpStatus.BAD_REQUEST,"Période invalide"); return db.query("select * from credit_request where submitted_at>=? and submitted_at<? order by submitted_at desc",mapper,start(from==null?MIN:from),start(to==null?MAX:to.plusDays(1)));}
 public Stats stats(LocalDate from,LocalDate to){var list=all(from,to);return new Stats(list.stream().filter(c->c.status().equals("PENDING")).count(),list.stream().filter(c->c.status().equals("ACCEPTED")).count(),list.stream().filter(c->c.status().equals("REFUSED")).count(),list.stream().filter(c->c.decidedAt()!=null).mapToDouble(c->Duration.between(c.submittedAt(),c.decidedAt()).toMillis()/3600000d).average().stream().boxed().findFirst().orElse(null));}
 @Transactional public Credit decide(String ref,String advisor,String status,String reason){
  if(!Set.of("ACCEPTED","REFUSED").contains(status==null?"":status)||reason==null||reason.isBlank()||reason.length()>1000)throw error(HttpStatus.BAD_REQUEST,"Décision et motif obligatoires");
  int updated=db.update("update credit_request set status=?,reason=?,advisor_id=?,decided_at=now() where reference=? and status='PENDING'",status,reason.trim(),advisor,ref);
  if(updated==0)throw error(HttpStatus.CONFLICT,"Demande absente ou déjà traitée");
  Credit c=db.query("select * from credit_request where reference=?",mapper,ref).getFirst();event("credit.decided",c);return c;
 }
 private void event(String topic,Credit c){try{UUID id=UUID.randomUUID();String payload=json.writeValueAsString(Map.of("eventId",id,"type",topic,"credit",c));db.update("insert into credit_outbox(event_id,reference,topic,payload) values(?,?,?,?)",id,c.reference(),topic,payload);}catch(Exception e){throw new IllegalStateException("Outbox",e);}}
 static ResponseStatusException error(HttpStatus s,String m){return new ResponseStatusException(s,m);}
}

package com.ebank.credittelegram;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
@Component class TelegramFlow {
 private final McpClient mcp;private final Map<Long,Draft> drafts=new ConcurrentHashMap<>();
 record Draft(int step,BigDecimal amount,int duration,UUID id,Instant expires){}
 TelegramFlow(McpClient mcp){this.mcp=mcp;}
 private Draft draft(int step,BigDecimal amount,int duration,UUID id){return new Draft(step,amount,duration,id,Instant.now().plusSeconds(900));}
 synchronized String message(long user,String text){String s=text.strip();Draft d=drafts.get(user);if(d!=null&&d.expires().isBefore(Instant.now())){drafts.remove(user);d=null;}
  try {
   if(s.equals("/cancel")||s.equalsIgnoreCase("ANNULER")){drafts.remove(user);return "Demande annulée. Aucun dépôt n’a été effectué par cette action.";}
   if(s.startsWith("/link ")){mcp.call("linkTelegram",Map.of("telegramId",user,"code",s.substring(6).strip()));drafts.remove(user);return "Compte associé. Utilisez /credit ou /status.";}
   if(s.equals("/status")){var list=mcp.call("getMyCreditRequests",Map.of("telegramId",user));if(list.isEmpty())return "Aucune demande.";StringBuilder b=new StringBuilder("Vos demandes :\n");for(var c:list){String status=switch(c.path("status").asText()){case "PENDING"->"En attente";case "ACCEPTED"->"Acceptée";default->"Refusée";};String line=c.path("reference").asText()+" : "+status+" — "+c.path("amount").asText()+" MAD\n";if(b.length()+line.length()>3800){b.append("Consultez Angular pour la suite.");break;}b.append(line);}return b.toString();}
   if(s.equals("/credit")){mcp.call("getMyCreditRequests",Map.of("telegramId",user));drafts.put(user,draft(1,null,0,UUID.randomUUID()));return "Quel montant souhaitez-vous emprunter (MAD) ?";}
   if(d==null)return "Bienvenue E-Bank. Associez Telegram depuis Angular avec /link CODE, puis /credit (nouvelle demande), /status (suivi) ou /cancel.";
   if(d.step()==1){BigDecimal a;try{a=new BigDecimal(s.replace(',','.'));if(a.signum()<=0||a.compareTo(new BigDecimal("1000000000"))>0||a.stripTrailingZeros().scale()>2)throw new NumberFormatException();}catch(NumberFormatException e){return "Montant invalide. Entrez un nombre positif, maximum 1 milliard, deux décimales.";}drafts.put(user,draft(2,a,0,d.id()));return "Durée en mois (1 à 360) ?";}
   if(d.step()==2){int n;try{n=Integer.parseInt(s);if(n<1||n>360)throw new NumberFormatException();}catch(NumberFormatException e){return "Durée invalide (1 à 360 mois).";}drafts.put(user,draft(3,d.amount(),n,d.id()));return "Récapitulatif : "+d.amount().toPlainString()+" MAD sur "+n+" mois. Tapez CONFIRMER pour déposer, ou /cancel. Aucun dépôt avant confirmation.";}
   if(!s.equalsIgnoreCase("CONFIRMER"))return "Tapez exactement CONFIRMER ou /cancel.";
   var c=mcp.call("createCreditRequest",Map.of("telegramId",user,"amount",d.amount(),"duration",d.duration(),"requestId",d.id().toString(),"confirmed",true));drafts.remove(user);return "Demande enregistrée. Référence : "+c.path("reference").asText()+" — "+c.path("status").asText()+" (PENDING = En attente).";
  }catch(McpClient.ToolError e){return e.getMessage();}catch(Exception e){return "Service momentanément indisponible. Vérifiez /status avant de recommencer. Si vous étiez à la confirmation, réessayez CONFIRMER avec la même demande.";}
 }
}

package com.ebank.creditservice;
import com.fasterxml.jackson.databind.*;import java.util.*;import java.math.BigDecimal;
import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import org.springframework.web.server.ResponseStatusException;
@RestController class McpController {
 private final CreditService credits;private final TelegramLinks links;private final ObjectMapper json;
 McpController(CreditService credits,TelegramLinks links,ObjectMapper json){this.credits=credits;this.links=links;this.json=json;}
 private Map<String,Object> tool(String name,String description,Map<String,Object> props,List<String> required){return Map.of("name",name,"description",description,"inputSchema",Map.of("type","object","properties",props,"required",required,"additionalProperties",false));}
 private List<Map<String,Object>> tools(){var integer=Map.of("type","integer");var string=Map.of("type","string");return List.of(tool("linkTelegram","Associer un compte Telegram avec un code Angular",Map.of("telegramId",integer,"code",string),List.of("telegramId","code")),tool("createCreditRequest","Déposer une demande explicitement confirmée par le client",Map.of("telegramId",integer,"amount",Map.of("type","number"),"duration",integer,"requestId",string,"confirmed",Map.of("type","boolean")),List.of("telegramId","amount","duration","requestId","confirmed")),tool("getMyCreditRequests","Consulter les demandes de l'identité Telegram associée",Map.of("telegramId",integer),List.of("telegramId")));}
 @PostMapping(value="/mcp",produces="application/json") public ResponseEntity<?> rpc(@RequestBody JsonNode req){
  String method=req.path("method").asText();JsonNode id=req.get("id");if(!"2.0".equals(req.path("jsonrpc").asText()))return ResponseEntity.badRequest().body(Map.of("error","JSON-RPC 2.0 required"));if(id==null)return ResponseEntity.accepted().build();
  Object result;try{switch(method){case "initialize" -> result=Map.of("protocolVersion","2025-03-26","capabilities",Map.of("tools",Map.of("listChanged",false)),"serverInfo",Map.of("name","ebank-credit","version","1.0.0"));case "ping" -> result=Map.of();case "tools/list" -> result=Map.of("tools",tools());case "tools/call" -> result=call(req.path("params"));default -> {return ResponseEntity.ok(Map.of("jsonrpc","2.0","id",id,"error",Map.of("code",-32601,"message","Method not found")));}}}catch(Exception e){return ResponseEntity.ok(Map.of("jsonrpc","2.0","id",id,"error",Map.of("code",-32602,"message","Invalid request")));}
  return ResponseEntity.ok(Map.of("jsonrpc","2.0","id",id,"result",result));
 }
 private Object call(JsonNode p){try{JsonNode a=p.path("arguments");if(!a.path("telegramId").isIntegralNumber()||!a.path("telegramId").canConvertToLong())throw new IllegalArgumentException();long t=a.path("telegramId").longValue();Object data=switch(p.path("name").asText()){
  case "linkTelegram" -> {links.bind(t,a.path("code").asText());yield Map.of("linked",true);}
  case "createCreditRequest" -> {if(!a.path("confirmed").isBoolean()||!a.path("confirmed").booleanValue()||!a.path("amount").isNumber()||!a.path("duration").isIntegralNumber()||!a.path("duration").canConvertToInt())throw new IllegalArgumentException();yield credits.create(links.client(t),a.path("amount").decimalValue(),a.path("duration").intValue(),"TELEGRAM",UUID.fromString(a.path("requestId").asText()));}
  case "getMyCreditRequests" -> credits.mine(links.client(t));default -> throw new IllegalArgumentException();};return Map.of("content",List.of(Map.of("type","text","text",json.writeValueAsString(data))),"isError",false);
 }catch(ResponseStatusException e){return failure(e.getReason());}catch(Exception e){return failure("Paramètres invalides ou service indisponible");}}
 private Map<String,Object> failure(String message){return Map.of("content",List.of(Map.of("type","text","text",message)),"isError",true);}
}

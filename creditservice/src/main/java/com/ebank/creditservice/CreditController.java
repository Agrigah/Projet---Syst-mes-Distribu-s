package com.ebank.creditservice;
import java.math.BigDecimal;import java.time.LocalDate;import java.util.*;
import org.springframework.web.bind.annotation.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.security.oauth2.jwt.Jwt;
@RestController @RequestMapping("/api/credits") class CreditController {
 private final CreditService service;private final TelegramLinks links;
 CreditController(CreditService service,TelegramLinks links){this.service=service;this.links=links;}
 record Deposit(BigDecimal amount,int duration,UUID requestId){} record Decision(String status,String reason){}
 @PostMapping public CreditService.Credit create(@AuthenticationPrincipal Jwt jwt,@RequestBody Deposit d){return service.create(jwt.getSubject(),d.amount(),d.duration(),"ANGULAR",d.requestId());}
 @GetMapping public List<CreditService.Credit> mine(@AuthenticationPrincipal Jwt jwt){return service.mine(jwt.getSubject());}
 @GetMapping("/{ref}") public CreditService.Credit own(@AuthenticationPrincipal Jwt jwt,@PathVariable String ref){return service.own(jwt.getSubject(),ref);}
 @PostMapping("/telegram/code") public Map<String,Object> code(@AuthenticationPrincipal Jwt jwt){return links.issue(jwt.getSubject());}
 @GetMapping("/telegram/link") public Map<String,Boolean> link(@AuthenticationPrincipal Jwt jwt){return Map.of("linked",links.linked(jwt.getSubject()));}
 @DeleteMapping("/telegram/link") public void unlink(@AuthenticationPrincipal Jwt jwt){links.unlink(jwt.getSubject());}
 @GetMapping("/advisor/requests") public List<CreditService.Credit> all(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){return service.all(from,to);}
 @GetMapping("/advisor/dashboard") public CreditService.Stats stats(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){return service.stats(from,to);}
 @PostMapping("/advisor/{ref}/decision") public CreditService.Credit decide(@AuthenticationPrincipal Jwt jwt,@PathVariable String ref,@RequestBody Decision d){return service.decide(ref,jwt.getSubject(),d.status(),d.reason());}
}

package com.monprojet.ebankservice.controllers;

import com.monprojet.ebankservice.entities.BankAccount;
import com.monprojet.ebankservice.services.EbankService;
import jakarta.ws.rs.OPTIONS;
import jakarta.ws.rs.Path;
import lombok.Getter;
import org.springframework.web.bind.annotation.*;

import java.util.List;
@RestController
public class EbankRestController {
    private EbankService ebankService;
    public EbankRestController (EbankService ebankService){
        this.ebankService =  ebankService;
    }

    @GetMapping("/accounts")
    public List<BankAccount> getAllBankAccounts(){
        return ebankService.getAllBankAccounts();
    }

    @PostMapping("/accounts")
    public BankAccount save(@RequestBody BankAccount account){
        return ebankService.save(account);
    }

    @GetMapping("/account/{id}")
    public BankAccount getBankAccountById(@PathVariable String id){

        return ebankService.getBankAccountById(id);
    }
}

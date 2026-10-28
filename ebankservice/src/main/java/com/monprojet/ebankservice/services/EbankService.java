package com.monprojet.ebankservice.services;

import com.monprojet.ebankservice.entities.BankAccount;
import com.monprojet.ebankservice.feign.CustomerRestClient;
import com.monprojet.ebankservice.model.Customer;
import com.monprojet.ebankservice.repository.BankAccountRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EbankService {
    private BankAccountRepository accountRepository;
    private CustomerRestClient customerRestClient;
    public EbankService(BankAccountRepository accountRepository, CustomerRestClient customerRestClient){
        this.accountRepository = accountRepository;
        this.customerRestClient = customerRestClient;
    }
    @McpTool(description = "Get all bank accounts")
    public List<BankAccount> getAllBankAccounts(){
        return accountRepository.findAll();
    }
    @McpTool(description = "Save a bank account")
    public BankAccount save(@McpToolParam(description = "the bank account to save (balance, type, customerId)") BankAccount account){
        try {
            Customer customer = customerRestClient.getCustomerById(account.getCustomerId());
            account.setId(UUID.randomUUID().toString());
            account.setCreatedAt(new Date());
            return accountRepository.save(account);
        }catch (Exception e){
            throw new RuntimeException(e.getMessage());
        }
    }
    @McpTool(description = "Get a bank account by id")
    public BankAccount getBankAccountById(@McpToolParam(description = "the bank account id") String id){
        BankAccount bankAccount = accountRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Account not found"));
        bankAccount.setCustomer(customerRestClient.getCustomerById(bankAccount.getCustomerId()));
        return bankAccount;
    }

}

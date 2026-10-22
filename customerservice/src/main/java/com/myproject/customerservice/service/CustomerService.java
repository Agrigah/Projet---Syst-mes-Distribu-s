package com.myproject.customerservice.service;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;
import com.myproject.customerservice.repository.CustomerRepository;
import com.myproject.customerservice.entities.Customer;


@Service 
public class CustomerService {
    private CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }
    @McpTool(description = "Get AllCustomers")
    public List<Customer> getAllCustomers() {
        return customerRepository.findAll();
    }
    @McpTool(description = "Find a customer by id")
    public Customer getCustomerById(@McpToolParam(description = "The customer id") Long id) {
        return customerRepository.findById(id).orElseThrow(()-> new RuntimeException("Customer not found"));
    }

    @McpTool(description = "Save a new customer")
    public Customer saveCustomer(@McpToolParam(description = "The customer to save (name, email)") Customer customer) {
        customer.setId(null);
        return customerRepository.save(customer);
    }
    @McpTool(description = "Delete a customer")
    public void deleteCustomer(@McpToolParam(description = "the customer id") Long id) {
        customerRepository.deleteById(id);
    } 

}

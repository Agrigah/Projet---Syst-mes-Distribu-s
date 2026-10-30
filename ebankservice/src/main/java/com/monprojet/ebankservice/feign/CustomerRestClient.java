package com.monprojet.ebankservice.feign;

import com.monprojet.ebankservice.model.Customer;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "customerservice")
public interface CustomerRestClient {

    @GetMapping("/customers/{id}")
    // si le service n'est pas disponible le circuit broker
    @CircuitBreaker(name ="customerService", fallbackMethod = "getDefaultCustomer")
    Customer getCustomerById(@PathVariable Long id);

    default Customer getDefaultCustomer(Long id, Exception e){
        return new Customer(id, "NoName", "NoEmail");
    }
}

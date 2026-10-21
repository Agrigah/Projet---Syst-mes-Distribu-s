package com.myproject.customerservice.repository;
import com.myproject.customerservice.entities.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CustomerRepository extends JpaRepository<Customer, Long> {

}

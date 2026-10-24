package com.myproject.customerservice;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import com.myproject.customerservice.entities.Customer;
import com.myproject.customerservice.service.CustomerService;


@SpringBootApplication
public class CustomerserviceApplication {

	public static void main(String[] args) {
		SpringApplication.run(CustomerserviceApplication.class, args);
	}

	@Bean 
	CommandLineRunner commandeLineRunner(CustomerService customerService) {
		return args -> {
			List<String> names = List.of("Fatima", "Mounir", "Yassine");
			names.forEach(name->{
				customerService.saveCustomer(Customer.builder()
						.name(name)
						.email(name+"@gmail.com")
						.build());
			});
	};
}
}
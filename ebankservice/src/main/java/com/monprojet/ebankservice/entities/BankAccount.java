package com.monprojet.ebankservice.entities;

import com.monprojet.ebankservice.model.Customer;
import jakarta.annotation.Nonnull;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import lombok.*;

import java.util.Date;
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter @Setter
public class BankAccount {
    @Id
    private String id;
    private Date createdAt;
    private String type;
    private double balance;
    private long customerId;
    @Transient  //pas la peine de prendre en consideration cet attrubut ignore le mem si ce n'est pas une classe
    private Customer customer;
}

package com.revpay.invoiceloanservice.model;

import com.revpay.invoiceloanservice.enums.AccountType;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class User {
    @Id
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, unique = true)
    private String phone;

    private boolean active = true;

    @Enumerated(EnumType.STRING)
    private AccountType accountType;
}

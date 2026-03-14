package com.revpay.invoiceloanservice.dto;
import lombok.*;
import java.math.BigDecimal;
@Data @NoArgsConstructor @AllArgsConstructor
public class LoanRepayRequest {
    private BigDecimal amount;
    private String pin;
}

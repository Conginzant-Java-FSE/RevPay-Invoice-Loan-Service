package com.revpay.invoiceloanservice.dto;
import lombok.*;
import java.math.BigDecimal;
@Data @NoArgsConstructor @AllArgsConstructor
public class LoanApplicationRequest {
    private BigDecimal loanAmount;
    private Integer tenureMonths;
    private String purpose;
}

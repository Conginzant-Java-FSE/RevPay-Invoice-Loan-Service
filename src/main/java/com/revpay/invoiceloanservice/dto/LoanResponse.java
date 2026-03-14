package com.revpay.invoiceloanservice.dto;
import com.revpay.invoiceloanservice.enums.LoanStatus;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class LoanResponse {
    private Long loanId;
    private BigDecimal loanAmount;
    private BigDecimal interestRate;
    private Integer tenureMonths;
    private BigDecimal emiAmount;
    private BigDecimal totalRepayable;
    private BigDecimal amountPaid;
    private BigDecimal outstandingAmount;
    private String purpose;
    private LoanStatus status;
    private String rejectionReason;
    private LocalDateTime disbursedAt;
    private LocalDateTime createdAt;
}

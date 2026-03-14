package com.revpay.invoiceloanservice.dto;
import lombok.*;
import java.math.BigDecimal;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class InvoiceSummaryResponse {
    private long totalInvoices;
    private long draftCount;
    private long sentCount;
    private long paidCount;
    private long overdueCount;
    private long cancelledCount;
    private BigDecimal totalPaidAmount;
    private BigDecimal totalOutstandingAmount;
}

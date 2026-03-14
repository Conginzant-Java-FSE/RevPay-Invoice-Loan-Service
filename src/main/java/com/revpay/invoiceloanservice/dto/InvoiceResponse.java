package com.revpay.invoiceloanservice.dto;
import com.revpay.invoiceloanservice.enums.InvoiceStatus;
import com.revpay.invoiceloanservice.enums.PaymentTerms;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class InvoiceResponse {
    private Long id;
    private String invoiceNumber;
    private String customerName;
    private String customerEmail;
    private String customerAddress;
    private LocalDate dueDate;
    private PaymentTerms paymentTerms;
    private BigDecimal totalAmount;
    private BigDecimal taxAmount;
    private InvoiceStatus status;
    private String notes;
    private List<LineItemResponse> lineItems;
    private LocalDateTime createdAt;
}

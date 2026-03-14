package com.revpay.invoiceloanservice.dto;
import com.revpay.invoiceloanservice.enums.PaymentTerms;
import lombok.*;
import java.time.LocalDate;
import java.util.List;
@Data @NoArgsConstructor @AllArgsConstructor
public class InvoiceRequest {
    private String customerName;
    private String customerEmail;
    private String customerAddress;
    private LocalDate dueDate;
    private PaymentTerms paymentTerms;
    private String notes;
    private List<LineItemRequest> lineItems;
}

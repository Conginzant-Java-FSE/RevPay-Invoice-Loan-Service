package com.revpay.invoiceloanservice.dto;
import lombok.*;
import java.math.BigDecimal;
@Data @NoArgsConstructor @AllArgsConstructor
public class LineItemRequest {
    private String description;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal taxPercent;
}

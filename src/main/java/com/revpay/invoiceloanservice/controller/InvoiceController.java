package com.revpay.invoiceloanservice.controller;

import com.revpay.invoiceloanservice.dto.*;
import com.revpay.invoiceloanservice.enums.InvoiceStatus;
import com.revpay.invoiceloanservice.service.InvoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/invoices")
public class InvoiceController {

    @Autowired private InvoiceService invoiceService;

    @PostMapping
    public ResponseEntity<ApiResponse<InvoiceResponse>> create(@RequestBody InvoiceRequest req) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Invoice created", invoiceService.createInvoice(req)));
    }

    @GetMapping
    public ResponseEntity<Page<InvoiceResponse>> getAll(
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(invoiceService.getAllInvoices(status, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "OK", invoiceService.getInvoice(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<InvoiceResponse>> update(
            @PathVariable Long id, @RequestBody InvoiceRequest req) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Invoice updated", invoiceService.updateInvoice(id, req)));
    }

    @PostMapping("/{id}/send")
    public ResponseEntity<ApiResponse<InvoiceResponse>> send(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Invoice sent", invoiceService.sendInvoice(id)));
    }

    @PostMapping("/{id}/mark-paid")
    public ResponseEntity<ApiResponse<InvoiceResponse>> markPaid(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Invoice marked as paid", invoiceService.markPaid(id)));
    }

    @DeleteMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancel(@PathVariable Long id) {
        invoiceService.cancelInvoice(id);
        return ResponseEntity.ok(new ApiResponse<>(true, "Invoice cancelled"));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<InvoiceSummaryResponse>> summary() {
        return ResponseEntity.ok(new ApiResponse<>(true, "OK", invoiceService.getInvoiceSummary()));
    }
}

package com.revpay.invoiceloanservice.service;

import com.revpay.invoiceloanservice.client.NotificationClient;
import com.revpay.invoiceloanservice.dto.*;
import com.revpay.invoiceloanservice.enums.InvoiceStatus;
import com.revpay.invoiceloanservice.enums.PaymentTerms;
import com.revpay.invoiceloanservice.model.*;
import com.revpay.invoiceloanservice.repository.*;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Service
public class InvoiceService {
    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

    @Autowired private InvoiceRepository invoiceRepo;
    @Autowired private UserRepository userRepo;
    @Autowired private NotificationClient notifClient;

    // ── Helper: current user from security context ─────────────────
    private User getLoggedInUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found: " + email));
    }

    // ── CREATE INVOICE ─────────────────────────────────────────────
    @Transactional
    public InvoiceResponse createInvoice(InvoiceRequest req) {
        User user = getLoggedInUser();

        Invoice invoice = new Invoice();
        invoice.setUser(user);
        invoice.setCustomerName(req.getCustomerName());
        invoice.setCustomerEmail(req.getCustomerEmail());
        invoice.setCustomerAddress(req.getCustomerAddress());
        invoice.setDueDate(resolveDueDate(req));
        invoice.setPaymentTerms(req.getPaymentTerms());
        invoice.setNotes(req.getNotes());
        invoice.setStatus(InvoiceStatus.DRAFT);
        invoice.setInvoiceNumber(generateInvoiceNumber());

        // Build line items and compute totals
        List<InvoiceLineItem> items = buildLineItems(req.getLineItems(), invoice);
        invoice.setLineItems(items);

        BigDecimal subtotal = items.stream()
            .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal tax = items.stream()
            .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()))
                .multiply(i.getTaxPercent().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        invoice.setTaxAmount(tax);
        invoice.setTotalAmount(subtotal.add(tax).setScale(2, RoundingMode.HALF_UP));

        invoiceRepo.save(invoice);
        log.info("Invoice {} created for user {}", invoice.getInvoiceNumber(), user.getEmail());
        return toResponse(invoice);
    }

    // ── GET ALL INVOICES ───────────────────────────────────────────
    public Page<InvoiceResponse> getAllInvoices(InvoiceStatus status, int page, int size) {
        User user = getLoggedInUser();
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<Invoice> pg = status != null
            ? invoiceRepo.findByUserAndStatusOrderByCreatedAtDesc(user, status, pageable)
            : invoiceRepo.findByUserOrderByCreatedAtDesc(user, pageable);
        return pg.map(this::toResponse);
    }

    // ── GET SINGLE INVOICE ─────────────────────────────────────────
    public InvoiceResponse getInvoice(Long id) {
        User user = getLoggedInUser();
        Invoice inv = invoiceRepo.findByIdAndUser(id, user)
            .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        return toResponse(inv);
    }

    // ── UPDATE INVOICE (only DRAFT) ────────────────────────────────
    @Transactional
    public InvoiceResponse updateInvoice(Long id, InvoiceRequest req) {
        User user = getLoggedInUser();
        Invoice invoice = invoiceRepo.findByIdAndUser(id, user)
            .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        if (invoice.getStatus() != InvoiceStatus.DRAFT)
            throw new IllegalStateException("Only DRAFT invoices can be updated");

        if (req.getCustomerName() != null)    invoice.setCustomerName(req.getCustomerName());
        if (req.getCustomerEmail() != null)   invoice.setCustomerEmail(req.getCustomerEmail());
        if (req.getCustomerAddress() != null) invoice.setCustomerAddress(req.getCustomerAddress());
        if (req.getNotes() != null)           invoice.setNotes(req.getNotes());
        if (req.getPaymentTerms() != null)    invoice.setPaymentTerms(req.getPaymentTerms());
        if (req.getDueDate() != null)         invoice.setDueDate(req.getDueDate());

        // Rebuild line items if provided
        if (req.getLineItems() != null && !req.getLineItems().isEmpty()) {
            invoice.getLineItems().clear();
            List<InvoiceLineItem> items = buildLineItems(req.getLineItems(), invoice);
            invoice.getLineItems().addAll(items);

            BigDecimal subtotal = items.stream()
                .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal tax = items.stream()
                .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()))
                    .multiply(i.getTaxPercent().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
            invoice.setTaxAmount(tax);
            invoice.setTotalAmount(subtotal.add(tax).setScale(2, RoundingMode.HALF_UP));
        }

        invoiceRepo.save(invoice);
        return toResponse(invoice);
    }

    // ── SEND INVOICE ───────────────────────────────────────────────
    @Transactional
    public InvoiceResponse sendInvoice(Long id) {
        User user = getLoggedInUser();
        Invoice invoice = invoiceRepo.findByIdAndUser(id, user)
            .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        if (invoice.getStatus() != InvoiceStatus.DRAFT)
            throw new IllegalStateException("Only DRAFT invoices can be sent");

        invoice.setStatus(InvoiceStatus.SENT);
        invoiceRepo.save(invoice);

        // Notify business owner + customer (in-app for owner)
        notify(user.getId(),
            "Invoice " + invoice.getInvoiceNumber() + " sent to " + invoice.getCustomerEmail(),
            "INVOICE_SENT");
        log.info("Invoice {} sent by {}", invoice.getInvoiceNumber(), user.getEmail());
        return toResponse(invoice);
    }

    // ── MARK PAID ──────────────────────────────────────────────────
    @Transactional
    public InvoiceResponse markPaid(Long id) {
        User user = getLoggedInUser();
        Invoice invoice = invoiceRepo.findByIdAndUser(id, user)
            .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        if (invoice.getStatus() == InvoiceStatus.PAID)
            throw new IllegalStateException("Invoice is already paid");
        if (invoice.getStatus() == InvoiceStatus.CANCELLED)
            throw new IllegalStateException("Cancelled invoice cannot be marked paid");

        invoice.setStatus(InvoiceStatus.PAID);
        invoiceRepo.save(invoice);

        notify(user.getId(),
            "Invoice " + invoice.getInvoiceNumber() + " marked as paid. Amount: ₹" + invoice.getTotalAmount(),
            "INVOICE_PAID");
        return toResponse(invoice);
    }

    // ── CANCEL INVOICE ─────────────────────────────────────────────
    @Transactional
    public void cancelInvoice(Long id) {
        User user = getLoggedInUser();
        Invoice invoice = invoiceRepo.findByIdAndUser(id, user)
            .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        if (invoice.getStatus() == InvoiceStatus.PAID)
            throw new IllegalStateException("Paid invoice cannot be cancelled");
        if (invoice.getStatus() == InvoiceStatus.CANCELLED)
            throw new IllegalStateException("Invoice is already cancelled");

        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoiceRepo.save(invoice);
    }

    // ── INVOICE SUMMARY (BUSINESS only) ───────────────────────────
    public InvoiceSummaryResponse getInvoiceSummary() {
        User user = getLoggedInUser();
        long total      = invoiceRepo.findByUserOrderByCreatedAtDesc(user, Pageable.unpaged()).getTotalElements();
        long draft      = invoiceRepo.countByUserAndStatus(user, InvoiceStatus.DRAFT);
        long sent       = invoiceRepo.countByUserAndStatus(user, InvoiceStatus.SENT);
        long paid       = invoiceRepo.countByUserAndStatus(user, InvoiceStatus.PAID);
        long overdue    = invoiceRepo.countByUserAndStatus(user, InvoiceStatus.OVERDUE);
        long cancelled  = invoiceRepo.countByUserAndStatus(user, InvoiceStatus.CANCELLED);

        BigDecimal paidAmt = invoiceRepo.sumAmountByUserAndStatus(user, InvoiceStatus.PAID);
        BigDecimal outstandingAmt = invoiceRepo.sumAmountByUserAndStatus(user, InvoiceStatus.SENT)
            .add(invoiceRepo.sumAmountByUserAndStatus(user, InvoiceStatus.OVERDUE));

        return InvoiceSummaryResponse.builder()
            .totalInvoices(total).draftCount(draft).sentCount(sent)
            .paidCount(paid).overdueCount(overdue).cancelledCount(cancelled)
            .totalPaidAmount(paidAmt).totalOutstandingAmount(outstandingAmt)
            .build();
    }

    // ── PRIVATE HELPERS ────────────────────────────────────────────
    private List<InvoiceLineItem> buildLineItems(List<LineItemRequest> reqs, Invoice invoice) {
        if (reqs == null || reqs.isEmpty()) return new ArrayList<>();
        return reqs.stream().map(r -> {
            InvoiceLineItem item = new InvoiceLineItem();
            item.setInvoice(invoice);
            item.setDescription(r.getDescription());
            item.setQuantity(r.getQuantity() != null ? r.getQuantity() : 1);
            item.setUnitPrice(r.getUnitPrice() != null ? r.getUnitPrice() : BigDecimal.ZERO);
            item.setTaxPercent(r.getTaxPercent() != null ? r.getTaxPercent() : BigDecimal.ZERO);
            BigDecimal subtotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal taxAmt = subtotal.multiply(item.getTaxPercent().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
            item.setLineTotal(subtotal.add(taxAmt).setScale(2, RoundingMode.HALF_UP));
            return item;
        }).collect(Collectors.toList());
    }

    private LocalDate resolveDueDate(InvoiceRequest req) {
        if (req.getDueDate() != null) return req.getDueDate();
        int days = 30;
        if (req.getPaymentTerms() != null) {
            days = switch (req.getPaymentTerms()) {
                case NET_7  -> 7;
                case NET_15 -> 15;
                case NET_30 -> 30;
                case NET_60 -> 60;
            };
        }
        return LocalDate.now().plusDays(days);
    }

    private String generateInvoiceNumber() {
        return "INV-" + DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now())
            + "-" + String.format("%04d", (int)(Math.random() * 9000) + 1000);
    }

    private InvoiceResponse toResponse(Invoice inv) {
        List<LineItemResponse> items = inv.getLineItems().stream()
            .map(i -> LineItemResponse.builder()
                .id(i.getId()).description(i.getDescription()).quantity(i.getQuantity())
                .unitPrice(i.getUnitPrice()).taxPercent(i.getTaxPercent()).lineTotal(i.getLineTotal())
                .build())
            .collect(Collectors.toList());
        return InvoiceResponse.builder()
            .id(inv.getId()).invoiceNumber(inv.getInvoiceNumber())
            .customerName(inv.getCustomerName()).customerEmail(inv.getCustomerEmail())
            .customerAddress(inv.getCustomerAddress()).dueDate(inv.getDueDate())
            .paymentTerms(inv.getPaymentTerms()).totalAmount(inv.getTotalAmount())
            .taxAmount(inv.getTaxAmount()).status(inv.getStatus()).notes(inv.getNotes())
            .lineItems(items).createdAt(inv.getCreatedAt())
            .build();
    }

    private void notify(Long userId, String msg, String type) {
        try { notifClient.createNotification(Map.of("userId", userId, "message", msg, "type", type)); }
        catch (Exception e) { log.warn("Notification failed: {}", e.getMessage()); }
    }
}

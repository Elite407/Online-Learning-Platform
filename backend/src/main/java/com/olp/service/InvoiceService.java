package com.olp.service;

import com.olp.dto.InvoiceResponse;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.PaymentRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Service generating simulated tax invoices and receipts (NFR-23, NFR-33).
 * Owned by Dhruvam (Invoice & Tax Auditor).
 */
@Service
public class InvoiceService {

    @org.springframework.beans.factory.annotation.Autowired(required=false) private PaymentPolicyService policies;
    private final PaymentRepository paymentRepository;

    public InvoiceService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceData(User requester, String orderId) {
        String query = orderId != null ? orderId.trim() : "";
        Payment payment = paymentRepository.findByOrderId(query)
                .or(() -> paymentRepository.findByOrderIdIgnoreCase(query))
                .or(() -> paymentRepository.findByInvoiceNumber(query))
                .or(() -> paymentRepository.findByPaymentId(query))
                .orElseThrow(() -> new ResourceNotFoundException("Payment receipt not found for identifier: " + orderId));

        if (requester == null) {
            throw new AccessDeniedException("Authentication required to access invoice.");
        }

        boolean isAdmin = "admin".equalsIgnoreCase(requester.getRole());
        boolean isOwner = payment.getStudent() != null && payment.getStudent().getId().equals(requester.getId());
        boolean isInstructor = payment.getCourse() != null && payment.getCourse().getInstructor() != null
                && payment.getCourse().getInstructor().getId().equals(requester.getId());

        if (!isAdmin && !isOwner && !isInstructor) {
            throw new AccessDeniedException("Unauthorized: You do not have permission to access this invoice.");
        }

        BigDecimal walletPaid = payment.getWalletAmountUsed() != null ? payment.getWalletAmountUsed() : BigDecimal.ZERO;
        BigDecimal total = payment.getAmount().add(walletPaid);
        BigDecimal base = total.divide(BigDecimal.ONE.add(policies == null ? new BigDecimal("0.18") : policies.value(policies.forOrder(payment.getOrderId()),"taxRate")), 2, RoundingMode.HALF_UP);
        BigDecimal gst = total.subtract(base);

        String instructorName = payment.getCourse().getInstructor() != null
                ? payment.getCourse().getInstructor().getName()
                : "Platform Instructor";

        return new InvoiceResponse(
                payment.getInvoiceNumber() != null ? payment.getInvoiceNumber() : "INV-2026-" + payment.getId(),
                payment.getOrderId(),
                payment.getPaymentId() != null ? payment.getPaymentId() : "PENDING",
                payment.getStudent().getId(),
                payment.getStudent().getName(),
                payment.getStudent().getEmail(),
                payment.getCourse().getId(),
                payment.getCourse().getTitle(),
                instructorName,
                base,
                gst,
                total,
                payment.getCurrency(),
                payment.getPaymentMethod(),
                payment.getCreatedAt()
        );
    }

    /**
     * Generates a printable HTML tax receipt with official company styling.
     */
    @Transactional(readOnly = true)
    public String generateInvoiceHtml(User requester, String orderId) {
        return TransactionalEmailTemplates.invoice(getInvoiceData(requester, orderId));
    }
}

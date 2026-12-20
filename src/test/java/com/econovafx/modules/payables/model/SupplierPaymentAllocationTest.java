package com.econovafx.modules.payables.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for the payment/invoice allocation invariant in the payables module.
 */
class SupplierPaymentAllocationTest {

    private SupplierInvoice invoice(String total) {
        SupplierInvoice invoice = new SupplierInvoice();
        invoice.setTotalAmount(new BigDecimal(total));
        return invoice;
    }

    private SupplierPayment payment(String total) {
        SupplierPayment payment = new SupplierPayment();
        payment.setTotalAmount(new BigDecimal(total));
        return payment;
    }

    @Test
    void partialAllocationUpdatesBothSides() {
        SupplierInvoice invoice = invoice("1000.00");
        SupplierPayment payment = payment("1000.00");

        payment.allocateToInvoice(invoice, new BigDecimal("400.00"));

        assertEquals(new BigDecimal("400.00"), invoice.getPaidAmount());
        assertEquals(new BigDecimal("600.00"), invoice.getPendingAmount());
        assertEquals(SupplierInvoice.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());

        assertEquals(new BigDecimal("400.00"), payment.getAllocatedAmount());
        assertEquals(new BigDecimal("600.00"), payment.getUnallocatedAmount());
        assertEquals(SupplierPayment.PaymentStatus.PARTIALLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void fullAllocationMarksBothSidesSettled() {
        SupplierInvoice invoice = invoice("250.00");
        SupplierPayment payment = payment("250.00");

        payment.allocateToInvoice(invoice, new BigDecimal("250.00"));

        assertEquals(0, invoice.getPendingAmount().compareTo(BigDecimal.ZERO));
        assertEquals(SupplierInvoice.InvoiceStatus.PAID, invoice.getStatus());

        assertEquals(0, payment.getUnallocatedAmount().compareTo(BigDecimal.ZERO));
        assertEquals(SupplierPayment.PaymentStatus.FULLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void allocationCannotExceedInvoicePendingBalance() {
        SupplierInvoice invoice = invoice("100.00");
        SupplierPayment payment = payment("500.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("200.00")));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void allocationCannotExceedPaymentUnallocatedBalance() {
        SupplierInvoice invoice = invoice("1000.00");
        SupplierPayment payment = payment("100.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("200.00")));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void unallocationReversesInvoiceAndPayment() {
        SupplierInvoice invoice = invoice("1000.00");
        SupplierPayment payment = payment("1000.00");
        payment.allocateToInvoice(invoice, new BigDecimal("1000.00"));

        payment.unallocateFromInvoice(invoice, new BigDecimal("300.00"));

        assertEquals(new BigDecimal("700.00"), invoice.getPaidAmount());
        assertEquals(new BigDecimal("300.00"), invoice.getPendingAmount());
        assertEquals(SupplierInvoice.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());

        assertEquals(new BigDecimal("700.00"), payment.getAllocatedAmount());
        assertEquals(new BigDecimal("300.00"), payment.getUnallocatedAmount());
        assertEquals(SupplierPayment.PaymentStatus.PARTIALLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void unallocatingEverythingReturnsBothSidesToPending() {
        SupplierInvoice invoice = invoice("1000.00");
        SupplierPayment payment = payment("1000.00");
        payment.allocateToInvoice(invoice, new BigDecimal("1000.00"));

        payment.unallocateFromInvoice(invoice, new BigDecimal("1000.00"));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("1000.00"), invoice.getPendingAmount());
        assertEquals(SupplierInvoice.InvoiceStatus.PENDING, invoice.getStatus());

        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("1000.00"), payment.getUnallocatedAmount());
        assertEquals(SupplierPayment.PaymentStatus.PENDING, payment.getStatus());
    }

    @Test
    void allocationRequiresAnInvoice() {
        SupplierPayment payment = payment("100.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(null, new BigDecimal("10.00")));
    }

    @Test
    void cancelledInvoiceRejectsPayments() {
        SupplierInvoice invoice = invoice("100.00");
        invoice.cancel("duplicate");
        SupplierPayment payment = payment("100.00");

        assertThrows(IllegalStateException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("10.00")));
    }

    @Test
    void cancelledPaymentCannotBeAllocated() {
        SupplierInvoice invoice = invoice("100.00");
        SupplierPayment payment = payment("100.00");
        payment.setStatus(SupplierPayment.PaymentStatus.CANCELLED);

        assertThrows(IllegalStateException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("10.00")));
    }
}

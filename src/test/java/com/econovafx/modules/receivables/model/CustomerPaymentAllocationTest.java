package com.econovafx.modules.receivables.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for the payment/invoice allocation invariant in the receivables module.
 */
class CustomerPaymentAllocationTest {

    private CustomerInvoice invoice(String total) {
        CustomerInvoice invoice = new CustomerInvoice();
        invoice.setTotalAmount(new BigDecimal(total));
        return invoice;
    }

    private CustomerPayment payment(String total) {
        CustomerPayment payment = new CustomerPayment();
        payment.setTotalAmount(new BigDecimal(total));
        return payment;
    }

    @Test
    void partialAllocationUpdatesBothSides() {
        CustomerInvoice invoice = invoice("1000.00");
        CustomerPayment payment = payment("1000.00");

        payment.allocateToInvoice(invoice, new BigDecimal("400.00"));

        assertEquals(new BigDecimal("400.00"), invoice.getPaidAmount());
        assertEquals(new BigDecimal("600.00"), invoice.getPendingAmount());
        assertEquals(CustomerInvoice.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());

        assertEquals(new BigDecimal("400.00"), payment.getAllocatedAmount());
        assertEquals(new BigDecimal("600.00"), payment.getUnallocatedAmount());
        assertEquals(CustomerPayment.PaymentStatus.PARTIALLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void fullAllocationMarksBothSidesSettled() {
        CustomerInvoice invoice = invoice("250.00");
        CustomerPayment payment = payment("250.00");

        payment.allocateToInvoice(invoice, new BigDecimal("250.00"));

        assertEquals(0, invoice.getPendingAmount().compareTo(BigDecimal.ZERO));
        assertEquals(CustomerInvoice.InvoiceStatus.PAID, invoice.getStatus());

        assertEquals(0, payment.getUnallocatedAmount().compareTo(BigDecimal.ZERO));
        assertEquals(CustomerPayment.PaymentStatus.FULLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void allocationCannotExceedInvoicePendingBalance() {
        CustomerInvoice invoice = invoice("100.00");
        CustomerPayment payment = payment("500.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("200.00")));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void allocationCannotExceedPaymentUnallocatedBalance() {
        CustomerInvoice invoice = invoice("1000.00");
        CustomerPayment payment = payment("100.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("200.00")));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void unallocationReversesInvoiceAndPayment() {
        CustomerInvoice invoice = invoice("1000.00");
        CustomerPayment payment = payment("1000.00");
        payment.allocateToInvoice(invoice, new BigDecimal("1000.00"));

        payment.unallocateFromInvoice(invoice, new BigDecimal("300.00"));

        assertEquals(new BigDecimal("700.00"), invoice.getPaidAmount());
        assertEquals(new BigDecimal("300.00"), invoice.getPendingAmount());
        assertEquals(CustomerInvoice.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());

        assertEquals(new BigDecimal("700.00"), payment.getAllocatedAmount());
        assertEquals(new BigDecimal("300.00"), payment.getUnallocatedAmount());
        assertEquals(CustomerPayment.PaymentStatus.PARTIALLY_ALLOCATED, payment.getStatus());
    }

    @Test
    void unallocatingEverythingReturnsBothSidesToPending() {
        CustomerInvoice invoice = invoice("1000.00");
        CustomerPayment payment = payment("1000.00");
        payment.allocateToInvoice(invoice, new BigDecimal("1000.00"));

        payment.unallocateFromInvoice(invoice, new BigDecimal("1000.00"));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("1000.00"), invoice.getPendingAmount());
        assertEquals(CustomerInvoice.InvoiceStatus.PENDING, invoice.getStatus());

        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("1000.00"), payment.getUnallocatedAmount());
        assertEquals(CustomerPayment.PaymentStatus.PENDING, payment.getStatus());
    }

    @Test
    void allocationRequiresAnInvoice() {
        CustomerPayment payment = payment("100.00");

        assertThrows(IllegalArgumentException.class,
                () -> payment.allocateToInvoice(null, new BigDecimal("10.00")));
    }

    @Test
    void cancelledInvoiceRejectsPayments() {
        CustomerInvoice invoice = invoice("100.00");
        invoice.cancel("duplicate");
        CustomerPayment payment = payment("100.00");

        assertThrows(IllegalStateException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("10.00")));
    }

    @Test
    void cancelledPaymentCannotBeAllocated() {
        CustomerInvoice invoice = invoice("100.00");
        CustomerPayment payment = payment("100.00");
        payment.setStatus(CustomerPayment.PaymentStatus.CANCELLED);

        assertThrows(IllegalStateException.class,
                () -> payment.allocateToInvoice(invoice, new BigDecimal("10.00")));
    }
}

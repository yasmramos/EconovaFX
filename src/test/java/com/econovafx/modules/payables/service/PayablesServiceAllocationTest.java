package com.econovafx.modules.payables.service;

import com.econovafx.modules.accounting.service.ExchangeDifferenceService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.billing.service.ThirdPartyService;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.payables.model.SupplierInvoice;
import com.econovafx.modules.payables.model.SupplierPayment;
import com.econovafx.modules.payables.repository.SupplierInvoiceRepository;
import com.econovafx.modules.payables.repository.SupplierPaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayablesServiceAllocationTest {

    @Mock
    private SupplierInvoiceRepository invoiceRepository;
    @Mock
    private SupplierPaymentRepository paymentRepository;
    @Mock
    private ThirdPartyService thirdPartyService;
    @Mock
    private TransactionService transactionService;
    @Mock
    private UserContext userContext;
    @Mock
    private ExchangeDifferenceService exchangeDifferenceService;

    private PayablesService service;

    @BeforeEach
    void setUp() {
        service = new PayablesService(invoiceRepository, paymentRepository, thirdPartyService,
                transactionService, userContext, exchangeDifferenceService);
    }

    @Test
    void allocationPersistsPaymentAndInvoice() {
        SupplierInvoice invoice = invoice(2L, "1000.00");
        SupplierPayment payment = payment(1L, "1000.00");

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));
        when(invoiceRepository.findById(2L)).thenReturn(Optional.of(invoice));

        service.allocatePaymentToInvoice(1L, 2L, new BigDecimal("400.00"));

        assertEquals(new BigDecimal("400.00"), invoice.getPaidAmount());
        assertEquals(new BigDecimal("600.00"), invoice.getPendingAmount());
        verify(paymentRepository).update(payment);
        verify(invoiceRepository).update(invoice);
    }

    @Test
    void unallocationReversesAndPersistsBothSides() {
        SupplierInvoice invoice = invoice(2L, "1000.00");
        invoice.setPaidAmount(new BigDecimal("400.00"));
        SupplierPayment payment = payment(1L, "1000.00");
        payment.setAllocatedAmount(new BigDecimal("400.00"));

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));
        when(invoiceRepository.findById(2L)).thenReturn(Optional.of(invoice));

        service.unallocatePaymentFromInvoice(1L, 2L, new BigDecimal("400.00"));

        assertEquals(0, invoice.getPaidAmount().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("1000.00"), invoice.getPendingAmount());
        assertEquals(0, payment.getAllocatedAmount().compareTo(BigDecimal.ZERO));
        verify(paymentRepository).update(payment);
        verify(invoiceRepository).update(invoice);
    }

    private SupplierInvoice invoice(Long id, String total) {
        SupplierInvoice invoice = new SupplierInvoice();
        invoice.setId(id);
        invoice.setInvoiceNumber("INV-" + id);
        invoice.setTotalAmount(new BigDecimal(total));
        return invoice;
    }

    private SupplierPayment payment(Long id, String total) {
        SupplierPayment payment = new SupplierPayment();
        payment.setId(id);
        payment.setPaymentNumber("PAY-" + id);
        payment.setTotalAmount(new BigDecimal(total));
        return payment;
    }
}

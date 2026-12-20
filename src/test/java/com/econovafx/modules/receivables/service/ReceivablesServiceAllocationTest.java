package com.econovafx.modules.receivables.service;

import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.billing.service.ThirdPartyService;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.receivables.model.CustomerInvoice;
import com.econovafx.modules.receivables.model.CustomerPayment;
import com.econovafx.modules.receivables.repository.CustomerInvoiceRepository;
import com.econovafx.modules.receivables.repository.CustomerPaymentRepository;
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
class ReceivablesServiceAllocationTest {

    @Mock
    private CustomerInvoiceRepository invoiceRepository;
    @Mock
    private CustomerPaymentRepository paymentRepository;
    @Mock
    private ThirdPartyService thirdPartyService;
    @Mock
    private TransactionService transactionService;
    @Mock
    private UserContext userContext;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private SystemConfigService systemConfigService;

    private ReceivablesService service;

    @BeforeEach
    void setUp() {
        service = new ReceivablesService(invoiceRepository, paymentRepository, thirdPartyService,
                transactionService, userContext, accountRepository, systemConfigService);
    }

    @Test
    void allocationPersistsPaymentAndInvoice() {
        CustomerInvoice invoice = invoice(2L, "1000.00");
        CustomerPayment payment = payment(1L, "1000.00");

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
        CustomerInvoice invoice = invoice(2L, "1000.00");
        invoice.setPaidAmount(new BigDecimal("400.00"));
        CustomerPayment payment = payment(1L, "1000.00");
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

    private CustomerInvoice invoice(Long id, String total) {
        CustomerInvoice invoice = new CustomerInvoice();
        invoice.setId(id);
        invoice.setInvoiceNumber("INV-" + id);
        invoice.setTotalAmount(new BigDecimal(total));
        return invoice;
    }

    private CustomerPayment payment(Long id, String total) {
        CustomerPayment payment = new CustomerPayment();
        payment.setId(id);
        payment.setPaymentNumber("PAY-" + id);
        payment.setTotalAmount(new BigDecimal(total));
        return payment;
    }
}

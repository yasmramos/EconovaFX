package com.econovafx.modules.accounting.service;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.IntercompanyElimination;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.core.service.CompanyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IntercompanyEliminationJournalTest {

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private TransactionService transactionService;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CompanyService companyService;

    private IntercompanyEliminationService service;

    @BeforeEach
    void setUp() {
        service = new IntercompanyEliminationService(
                transactionRepository, transactionService, accountRepository, companyService);
    }

    @Test
    void createsOneAdjustmentTransactionPerOriginalTransaction() {
        Account receivable = account("1.1.3.01", "Cuentas por cobrar", 10L);
        Account payable = account("2.1.3.01", "Cuentas por pagar", 20L);
        when(accountRepository.findByCode("1.1.3.01")).thenReturn(Optional.of(receivable));
        when(accountRepository.findByCode("2.1.3.01")).thenReturn(Optional.of(payable));

        Transaction saved = new Transaction();
        saved.setId(99L);
        saved.setNumber("CONS-ADJ-1");
        when(transactionService.createTransaction(any(Transaction.class), anyList(), anyString())).thenReturn(saved);

        IntercompanyElimination first = elimination(1L, 500);
        IntercompanyElimination second = elimination(1L, 300);
        IntercompanyElimination other = elimination(2L, 200);

        List<Long> ids = service.generateEliminationJournalEntries(
                List.of(first, second, other), LocalDate.of(2026, 12, 31));

        assertEquals(2, ids.size());
        assertEquals(List.of(99L, 99L), ids);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TransactionService.TransactionEntryData>> entries =
                ArgumentCaptor.forClass(List.class);
        verify(transactionService, times(2)).createTransaction(
                any(Transaction.class), entries.capture(), anyString());
        assertEquals(4, entries.getAllValues().get(0).size());
        assertEquals(2, entries.getAllValues().get(1).size());
        assertTrue(entries.getAllValues().stream()
                .flatMap(List::stream)
                .allMatch(entry -> entry.getDebitAmount().compareTo(BigDecimal.ZERO) >= 0
                        && entry.getCreditAmount().compareTo(BigDecimal.ZERO) >= 0));
    }

    @Test
    void skipsEliminationsWithoutOriginalTransactionOrAmount() {
        IntercompanyElimination noOriginal = elimination(null, 100);
        IntercompanyElimination zeroAmount = elimination(1L, 0);

        assertTrue(service.generateEliminationJournalEntries(
                List.of(noOriginal, zeroAmount), LocalDate.of(2026, 12, 31)).isEmpty());
        verifyNoInteractions(transactionService);
    }

    @Test
    void skipsEliminationsWhoseAccountsDoNotExist() {
        when(accountRepository.findByCode(anyString())).thenReturn(Optional.empty());

        assertTrue(service.generateEliminationJournalEntries(
                List.of(elimination(1L, 100)), LocalDate.of(2026, 12, 31)).isEmpty());
        verify(transactionService, never()).createTransaction(any(), anyList(), anyString());
    }

    @Test
    void swallowsTransactionCreationErrorsAndContinues() {
        when(accountRepository.findByCode(anyString()))
                .thenReturn(Optional.of(account("1.1.3.01", "Cuentas por cobrar", 10L)));
        when(transactionService.createTransaction(any(Transaction.class), anyList(), anyString()))
                .thenThrow(new RuntimeException("posting failure"));

        assertTrue(service.generateEliminationJournalEntries(
                List.of(elimination(1L, 100)), LocalDate.of(2026, 12, 31)).isEmpty());
    }

    private IntercompanyElimination elimination(Long originalTransactionId, long amount) {
        IntercompanyElimination elimination = new IntercompanyElimination(
                IntercompanyElimination.EliminationType.RECEIVABLE_PAYABLE,
                "Intercompany balance",
                1L, 2L,
                "1.1.3.01", "2.1.3.01",
                BigDecimal.valueOf(amount), LocalDate.of(2026, 6, 30));
        elimination.setOriginalTransactionId(originalTransactionId);
        return elimination;
    }

    private Account account(String code, String name, Long id) {
        Account account = new Account(code, name, AccountType.ASSET);
        account.setId(id);
        return account;
    }
}

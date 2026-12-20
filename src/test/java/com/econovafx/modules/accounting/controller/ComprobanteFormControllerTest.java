package com.econovafx.modules.accounting.controller;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Verifies how an existing entry's account is expanded back into the form's
 * CTA/SBCTA/SCTRO/ANAL/EPIG columns when a voucher is opened for editing.
 */
@ExtendWith(TestDatabaseExtension.class)
class ComprobanteFormControllerTest {

    private static Account account(long id, String code, Account parent) {
        Account account = new Account(code, "Account " + code, AccountType.ASSET);
        account.setId(id);
        account.setParentAccount(parent);
        return account;
    }

    @Test
    void deepAccountFillsEveryAncestorColumn() {
        Account root = account(1L, "1", null);
        Account child = account(2L, "1.1", root);
        Account leaf = account(3L, "1.1.1", child);

        ComprobanteFormController.EntryRow row =
                new ComprobanteFormController.EntryRow("100.0000", "0.0000");
        ComprobanteFormController.applyAccountHierarchy(row, leaf);

        assertSame(root, row.getCtaAccount());
        assertSame(child, row.getSbctaAccount());
        assertSame(leaf, row.getSctroAccount());
        assertNull(row.getAnalAccount());
        assertNull(row.getEpigAccount());
        assertSame(leaf, row.getFinalAccount());
    }

    @Test
    void rootAccountOnlyFillsCta() {
        Account root = account(10L, "4", null);

        ComprobanteFormController.EntryRow row =
                new ComprobanteFormController.EntryRow("0.0000", "50.0000");
        ComprobanteFormController.applyAccountHierarchy(row, root);

        assertSame(root, row.getCtaAccount());
        assertNull(row.getSbctaAccount());
        assertNull(row.getSctroAccount());
        assertNull(row.getAnalAccount());
        assertNull(row.getEpigAccount());
        assertSame(root, row.getFinalAccount());
    }

    @Test
    void nullAccountClearsEveryColumn() {
        ComprobanteFormController.EntryRow row =
                new ComprobanteFormController.EntryRow("0.00", "0.00");
        ComprobanteFormController.applyAccountHierarchy(row, null);

        assertNull(row.getCtaAccount());
        assertNull(row.getSbctaAccount());
        assertNull(row.getSctroAccount());
        assertNull(row.getAnalAccount());
        assertNull(row.getEpigAccount());
    }

    @Test
    void zeroAmountsAreHiddenAndCollapseToBlank() {
        assertEquals("", ComprobanteFormController.visibleAmount(null));
        assertEquals("", ComprobanteFormController.visibleAmount(""));
        assertEquals("", ComprobanteFormController.visibleAmount("0"));
        assertEquals("", ComprobanteFormController.visibleAmount("0.00"));
        assertEquals("", ComprobanteFormController.visibleAmount("0.0000"));
        assertEquals("100.00", ComprobanteFormController.visibleAmount("100.00"));

        assertEquals("", ComprobanteFormController.normalizeAmount("0.00"));
        assertEquals("100.00", ComprobanteFormController.normalizeAmount("100.00"));
        assertThrows(NumberFormatException.class,
                () -> ComprobanteFormController.normalizeAmount("not-a-number"));
    }
}

package com.econovafx.modules.accounting.service;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import io.avaje.inject.Component;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Generates the mandatory accounting reports of Resolution 340/2004:
 * Trial Balance, General Ledger and the Voucher History file.
 *
 * <p>All amounts are computed from vouchers in POSTED status, which is what the
 * regulation treats as a definitive movement.
 */
@Component
public class AccountingReportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final LocalDate EPOCH = LocalDate.of(1900, 1, 1);

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    @Inject
    public AccountingReportService(AccountRepository accountRepository,
                                   TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Trial Balance at major-account level.
     *
     * <p>This is the legacy gross-movement view used by the simple table. The
     * official printed report required by Resolution 340/2004 uses
     * {@link #generateTrialBalanceReport(LocalDate, LocalDate, boolean)}.
     *
     * @param startDate          period start date
     * @param endDate            period end date
     * @param includeSubAccounts when {@code false} sub-accounts are rolled up
     *                           into their major account; when {@code true} they
     *                           are shown as separate rows
     * @return one row per account with movements (debit, credit and balance)
     */
    public List<TrialBalanceRow> generateTrialBalance(LocalDate startDate, LocalDate endDate,
                                                      boolean includeSubAccounts) {
        Map<Long, BigDecimal[]> movements = movementsByAccount(startDate, endDate);
        List<Account> accounts = accountRepository.findAll();
        Map<Long, List<Account>> childrenByParent = childrenByParent(accounts);

        List<TrialBalanceRow> rows = new ArrayList<>();

        if (includeSubAccounts) {
            for (Account account : accounts) {
                BigDecimal[] move = movements.getOrDefault(account.getId(), new BigDecimal[]{ZERO, ZERO});
                if (isZero(move)) {
                    continue;
                }
                rows.add(toTrialBalanceRow(account, move));
            }
        } else {
            for (Account account : accounts) {
                if (account.getParentAccount() != null) {
                    continue; // rolled up into its major account
                }
                BigDecimal[] total = new BigDecimal[]{ZERO, ZERO};
                accumulate(account, movements, childrenByParent, total);
                if (isZero(total)) {
                    continue;
                }
                rows.add(toTrialBalanceRow(account, total));
            }
        }

        return rows;
    }

    /**
     * Official Balance de Comprobación de Saldos layout required by Resolution
     * 340/2004: net period movement and accumulated balance per account, with
     * parent accounts aggregating their descendants.
     *
     * <p>The period columns cover {@code startDate..endDate}. The accumulated
     * columns cover the fiscal year of {@code endDate}: opening balances from
     * earlier years plus movements from January 1 to {@code endDate}. Profit
     * and loss accounts start each fiscal year at zero, so their prior-year
     * movements are not carried into the accumulated column.
     *
     * @param startDate          period start date
     * @param endDate            period end date
     * @param includeSubAccounts when {@code false} only root accounts are
     *                           listed, each with its subtree totals; when
     *                           {@code true} every account is listed with its
     *                           own movements, which is the official detail
     *                           layout
     * @return the report lines and its balanced totals
     */
    public TrialBalanceReport generateTrialBalanceReport(LocalDate startDate, LocalDate endDate,
                                                         boolean includeSubAccounts) {
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(endDate, "endDate");
        LocalDate fiscalYearStart = LocalDate.of(endDate.getYear(), 1, 1);
        Map<Long, Movement> opening = new HashMap<>();
        Map<Long, Movement> yearToDate = new HashMap<>();
        Map<Long, Movement> period = new HashMap<>();

        List<Transaction> transactions = new ArrayList<>();
        for (Transaction transaction : transactionRepository.findPostedByDateRange(EPOCH, endDate)) {
            if (!"OPENING".equalsIgnoreCase(transaction.getType())) {
                transactions.add(transaction);
            }
        }
        Transaction openingTransaction = latestOpeningTransaction(endDate.getYear());
        if (openingTransaction != null) {
            transactions.add(openingTransaction);
        }

        for (Transaction transaction : transactions) {
            LocalDate date = transaction.getDate();
            boolean isOpening = "OPENING".equalsIgnoreCase(transaction.getType());
            for (TransactionEntry entry : transaction.getEntries()) {
                Long accountId = entry.getAccount().getId();
                BigDecimal debit = amount(entry.getDebitAmount());
                BigDecimal credit = amount(entry.getCreditAmount());

                if (isOpening) {
                    if (openingFiscalYear(transaction) <= endDate.getYear()) {
                        opening.computeIfAbsent(accountId, k -> new Movement()).add(debit, credit);
                    }
                    continue;
                }
                if (date.isBefore(fiscalYearStart)) {
                    opening.computeIfAbsent(accountId, k -> new Movement()).add(debit, credit);
                } else {
                    yearToDate.computeIfAbsent(accountId, k -> new Movement()).add(debit, credit);
                }
                if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
                    period.computeIfAbsent(accountId, k -> new Movement()).add(debit, credit);
                }
            }
        }

        List<Account> accounts = accountRepository.findAll();
        Map<Long, List<Account>> childrenByParent = childrenByParent(accounts);
        Set<Long> accountIds = new HashSet<>();
        for (Account account : accounts) {
            accountIds.add(account.getId());
        }

        boolean rollUp = !includeSubAccounts;
        Map<Long, Totals> totalsByAccount = new HashMap<>();
        for (Account account : accounts) {
            subtreeTotals(account, opening, yearToDate, period, childrenByParent, rollUp, totalsByAccount);
        }

        List<TrialBalanceLine> lines = new ArrayList<>();
        for (Account account : accounts) {
            Totals totals = totalsByAccount.get(account.getId());
            if (totals == null || !totals.hasMovements()) {
                continue;
            }
            if (!includeSubAccounts && !isRoot(account, accountIds)) {
                continue;
            }
            lines.add(toTrialBalanceLine(account, totals));
        }

        BigDecimal totalPeriodDebit = ZERO;
        BigDecimal totalPeriodCredit = ZERO;
        BigDecimal totalAccumulatedDebit = ZERO;
        BigDecimal totalAccumulatedCredit = ZERO;
        for (Account account : accounts) {
            if (!includeSubAccounts && !isRoot(account, accountIds)) {
                continue;
            }
            Totals totals = totalsByAccount.get(account.getId());
            if (totals == null) {
                continue;
            }
            BigDecimal periodNet = totals.period.net();
            BigDecimal accumulatedNet = totals.accumulated().net();
            totalPeriodDebit = totalPeriodDebit.add(positive(periodNet));
            totalPeriodCredit = totalPeriodCredit.add(negative(periodNet));
            totalAccumulatedDebit = totalAccumulatedDebit.add(positive(accumulatedNet));
            totalAccumulatedCredit = totalAccumulatedCredit.add(negative(accumulatedNet));
        }

        return new TrialBalanceReport(startDate, endDate, fiscalYearStart, lines,
                totalPeriodDebit, totalPeriodCredit,
                totalAccumulatedDebit, totalAccumulatedCredit);
    }

    /**
     * Official Estado de Rendimiento Financiero (income statement).
     *
     * <p>The period column covers {@code startDate..endDate}; the accumulated
     * column covers January 1 of the period's fiscal year through
     * {@code endDate}. Revenue accounts are shown at their credit net and
     * expense accounts at their debit net, so both sections read as positive
     * amounts. Opening vouchers are balance-sheet entries and are excluded.
     *
     * @param startDate period start date
     * @param endDate   period end date
     * @return revenue and expense lines with subtotals and the period result
     */
    public IncomeStatementReport generateIncomeStatementReport(LocalDate startDate, LocalDate endDate) {
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(endDate, "endDate");
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must not be after endDate");
        }
        LocalDate fiscalYearStart = LocalDate.of(endDate.getYear(), 1, 1);
        Map<Long, Movement> period = new HashMap<>();
        Map<Long, Movement> accumulated = new HashMap<>();

        for (Transaction transaction : transactionRepository.findPostedByDateRange(fiscalYearStart, endDate)) {
            if ("OPENING".equalsIgnoreCase(transaction.getType())) {
                continue;
            }
            LocalDate date = transaction.getDate();
            for (TransactionEntry entry : transaction.getEntries()) {
                Account account = entry.getAccount();
                if (account == null || account.getType() == null) {
                    continue;
                }
                AccountType type = account.getType();
                if (type != AccountType.REVENUE && type != AccountType.EXPENSE) {
                    continue;
                }
                BigDecimal debit = amount(entry.getDebitAmount());
                BigDecimal credit = amount(entry.getCreditAmount());
                accumulated.computeIfAbsent(account.getId(), k -> new Movement()).add(debit, credit);
                if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
                    period.computeIfAbsent(account.getId(), k -> new Movement()).add(debit, credit);
                }
            }
        }

        List<IncomeStatementLine> revenues = new ArrayList<>();
        List<IncomeStatementLine> expenses = new ArrayList<>();
        for (Account account : accountRepository.findAll()) {
            AccountType type = account.getType();
            if (type != AccountType.REVENUE && type != AccountType.EXPENSE) {
                continue;
            }
            Movement periodMovement = period.get(account.getId());
            Movement accumulatedMovement = accumulated.get(account.getId());
            BigDecimal periodAmount = periodMovement == null ? ZERO
                    : signedAmount(type, periodMovement.debit, periodMovement.credit);
            BigDecimal accumulatedAmount = accumulatedMovement == null ? ZERO
                    : signedAmount(type, accumulatedMovement.debit, accumulatedMovement.credit);
            if (periodAmount.signum() == 0 && accumulatedAmount.signum() == 0) {
                continue;
            }
            IncomeStatementLine line = new IncomeStatementLine(account.getCode(), account.getName(),
                    type, periodAmount, accumulatedAmount);
            if (type == AccountType.REVENUE) {
                revenues.add(line);
            } else {
                expenses.add(line);
            }
        }
        Comparator<IncomeStatementLine> byCode = Comparator.comparing(
                IncomeStatementLine::accountCode, Comparator.nullsLast(String::compareTo));
        revenues.sort(byCode);
        expenses.sort(byCode);

        BigDecimal totalRevenuePeriod = total(revenues, IncomeStatementLine::periodAmount);
        BigDecimal totalRevenueAccumulated = total(revenues, IncomeStatementLine::accumulatedAmount);
        BigDecimal totalExpensePeriod = total(expenses, IncomeStatementLine::periodAmount);
        BigDecimal totalExpenseAccumulated = total(expenses, IncomeStatementLine::accumulatedAmount);

        return new IncomeStatementReport(startDate, endDate, fiscalYearStart,
                revenues, expenses,
                totalRevenuePeriod, totalRevenueAccumulated,
                totalExpensePeriod, totalExpenseAccumulated,
                totalRevenuePeriod.subtract(totalExpensePeriod),
                totalRevenueAccumulated.subtract(totalExpenseAccumulated));
    }

    /**
     * General Ledger of one account: opening balance (movements before the
     * period), period movements with a running balance, and closing balance.
     *
     * @param accountId account to inspect
     * @param startDate period start date
     * @param endDate   period end date
     * @return the account's general ledger
     */
    public GeneralLedger generateGeneralLedger(Long accountId, LocalDate startDate, LocalDate endDate) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountId));

        BigDecimal openingBalance = ZERO;
        for (Transaction transaction : transactionRepository.findPostedByDateRange(EPOCH, startDate.minusDays(1))) {
            for (TransactionEntry entry : transaction.getEntries()) {
                if (entry.getAccount().getId().equals(accountId)) {
                    openingBalance = openingBalance.add(
                            signedAmount(account.getType(), entry.getDebitAmount(), entry.getCreditAmount()));
                }
            }
        }

        List<LedgerLine> lines = new ArrayList<>();
        BigDecimal running = openingBalance;
        for (Transaction transaction : transactionRepository.findPostedByDateRange(startDate, endDate)) {
            for (TransactionEntry entry : transaction.getEntries()) {
                if (entry.getAccount().getId().equals(accountId)) {
                    running = running.add(
                            signedAmount(account.getType(), entry.getDebitAmount(), entry.getCreditAmount()));
                    lines.add(new LedgerLine(
                            transaction.getId(),
                            transaction.getNumber(),
                            transaction.getDate(),
                            entry.getDescription() != null ? entry.getDescription() : transaction.getDescription(),
                            entry.getDebitAmount(),
                            entry.getCreditAmount(),
                            running));
                }
            }
        }

        return new GeneralLedger(account.getId(), account.getCode(), account.getName(),
                openingBalance, lines, running);
    }

    /**
     * Voucher History file for the period.
     *
     * @param startDate         start date
     * @param endDate           end date
     * @param accountCodeFilter optional filter by account code (contains)
     * @return vouchers with their entries
     */
    public List<VoucherRecord> generateVoucherHistory(LocalDate startDate, LocalDate endDate,
                                                      String accountCodeFilter) {
        boolean filter = accountCodeFilter != null && !accountCodeFilter.isBlank();
        List<VoucherRecord> result = new ArrayList<>();

        for (Transaction transaction : transactionRepository.findPostedByDateRange(startDate, endDate)) {
            List<VoucherEntryLine> entries = new ArrayList<>();
            BigDecimal totalDebit = ZERO;
            BigDecimal totalCredit = ZERO;

            for (TransactionEntry entry : transaction.getEntries()) {
                Account entryAccount = entry.getAccount();
                if (filter && !entryAccount.getCode().contains(accountCodeFilter)) {
                    continue;
                }
                entries.add(new VoucherEntryLine(entryAccount.getCode(), entryAccount.getName(),
                        entry.getDebitAmount(), entry.getCreditAmount()));
                totalDebit = totalDebit.add(entry.getDebitAmount());
                totalCredit = totalCredit.add(entry.getCreditAmount());
            }

            if (filter && entries.isEmpty()) {
                continue;
            }

            result.add(new VoucherRecord(transaction.getId(), transaction.getNumber(), transaction.getDate(),
                    transaction.getDescription(), entries, totalDebit, totalCredit));
        }

        return result;
    }

    /**
     * Checks that a voucher balances (debit = credit).
     *
     * @param transactionId voucher to validate
     * @return {@code true} when total debits equal total credits
     */
    public boolean validateVoucherBalance(Long transactionId) {
        BigDecimal debit = ZERO;
        BigDecimal credit = ZERO;
        for (TransactionEntry entry : transactionRepository.findEntriesByTransaction(transactionId)) {
            debit = debit.add(entry.getDebitAmount());
            credit = credit.add(entry.getCreditAmount());
        }
        return debit.compareTo(credit) == 0;
    }

    private Map<Long, BigDecimal[]> movementsByAccount(LocalDate startDate, LocalDate endDate) {
        Map<Long, BigDecimal[]> movements = new HashMap<>();
        for (Transaction transaction : transactionRepository.findPostedByDateRange(startDate, endDate)) {
            for (TransactionEntry entry : transaction.getEntries()) {
                BigDecimal[] move = movements.computeIfAbsent(entry.getAccount().getId(),
                        k -> new BigDecimal[]{ZERO, ZERO});
                move[0] = move[0].add(entry.getDebitAmount());
                move[1] = move[1].add(entry.getCreditAmount());
            }
        }
        return movements;
    }

    private Map<Long, List<Account>> childrenByParent(List<Account> accounts) {
        Map<Long, List<Account>> children = new HashMap<>();
        for (Account account : accounts) {
            if (account.getParentAccount() != null) {
                children.computeIfAbsent(account.getParentAccount().getId(), k -> new ArrayList<>()).add(account);
            }
        }
        return children;
    }

    private void accumulate(Account account, Map<Long, BigDecimal[]> movements,
                            Map<Long, List<Account>> childrenByParent, BigDecimal[] total) {
        BigDecimal[] own = movements.get(account.getId());
        if (own != null) {
            total[0] = total[0].add(own[0]);
            total[1] = total[1].add(own[1]);
        }
        for (Account child : childrenByParent.getOrDefault(account.getId(), List.of())) {
            accumulate(child, movements, childrenByParent, total);
        }
    }

    private TrialBalanceRow toTrialBalanceRow(Account account, BigDecimal[] move) {
        BigDecimal net = signedAmount(account.getType(), move[0], move[1]);
        return new TrialBalanceRow(account.getCode(), account.getName(), account.getType(),
                move[0], move[1], net);
    }

    private BigDecimal signedAmount(AccountType type, BigDecimal debit, BigDecimal credit) {
        return switch (type) {
            case ASSET, EXPENSE -> debit.subtract(credit);
            case LIABILITY, EQUITY, REVENUE -> credit.subtract(debit);
        };
    }

    private boolean isZero(BigDecimal[] move) {
        return move[0].compareTo(ZERO) == 0 && move[1].compareTo(ZERO) == 0;
    }

    private Totals subtreeTotals(Account account,
                                 Map<Long, Movement> opening,
                                 Map<Long, Movement> yearToDate,
                                 Map<Long, Movement> period,
                                 Map<Long, List<Account>> childrenByParent,
                                 boolean includeChildren,
                                 Map<Long, Totals> memo) {
        Totals cached = memo.get(account.getId());
        if (cached != null) {
            return cached;
        }

        Totals totals = new Totals();
        Movement ownPeriod = period.get(account.getId());
        Movement ownYearToDate = yearToDate.get(account.getId());
        Movement ownOpening = opening.get(account.getId());
        if (ownPeriod != null) {
            totals.period.add(ownPeriod);
        }
        if (ownYearToDate != null) {
            totals.yearToDate.add(ownYearToDate);
        }
        if (ownOpening != null && isBalanceSheet(account.getType())) {
            totals.opening.add(ownOpening);
        }
        if (includeChildren) {
            for (Account child : childrenByParent.getOrDefault(account.getId(), List.of())) {
                totals.add(subtreeTotals(child, opening, yearToDate, period, childrenByParent,
                        true, memo));
            }
        }

        memo.put(account.getId(), totals);
        return totals;
    }

    private TrialBalanceLine toTrialBalanceLine(Account account, Totals totals) {
        BigDecimal periodNet = totals.period.net();
        BigDecimal accumulatedNet = totals.accumulated().net();
        return new TrialBalanceLine(account.getCode(), account.getName(), account.getType(),
                positive(periodNet), negative(periodNet),
                positive(accumulatedNet), negative(accumulatedNet),
                periodNet, accumulatedNet);
    }

    private boolean isRoot(Account account, Set<Long> accountIds) {
        return account.getParentAccount() == null
                || !accountIds.contains(account.getParentAccount().getId());
    }

    private boolean isBalanceSheet(AccountType type) {
        return type == AccountType.ASSET || type == AccountType.LIABILITY || type == AccountType.EQUITY;
    }

    private Transaction latestOpeningTransaction(int fiscalYear) {
        Transaction latest = null;
        int latestYear = Integer.MIN_VALUE;
        for (Transaction transaction : transactionRepository.findByType("OPENING")) {
            if (transaction.getStatus() != TransactionStatus.POSTED) {
                continue;
            }
            int year = openingFiscalYear(transaction);
            if (year <= fiscalYear && year > latestYear) {
                latest = transaction;
                latestYear = year;
            }
        }
        return latest;
    }

    private int openingFiscalYear(Transaction transaction) {
        String reference = transaction.getReference();
        if (reference != null && reference.startsWith("OPENING-")) {
            try {
                return Integer.parseInt(reference.substring("OPENING-".length()));
            } catch (NumberFormatException ignored) {
                // Fall through to the transaction year.
            }
        }
        return transaction.getDate() != null ? transaction.getDate().getYear() : Integer.MAX_VALUE;
    }

    private BigDecimal amount(BigDecimal value) {
        return value != null ? value : ZERO;
    }

    private static BigDecimal total(List<IncomeStatementLine> lines,
                                    java.util.function.Function<IncomeStatementLine, BigDecimal> getter) {
        BigDecimal total = ZERO;
        for (IncomeStatementLine line : lines) {
            total = total.add(getter.apply(line));
        }
        return total;
    }

    private BigDecimal positive(BigDecimal value) {
        return value.signum() > 0 ? value : ZERO;
    }

    private BigDecimal negative(BigDecimal value) {
        return value.signum() < 0 ? value.negate() : ZERO;
    }

    /** Debit/credit accumulator for one account or a subtree. */
    private static final class Movement {
        private BigDecimal debit = ZERO;
        private BigDecimal credit = ZERO;

        private void add(BigDecimal debit, BigDecimal credit) {
            this.debit = this.debit.add(debit);
            this.credit = this.credit.add(credit);
        }

        private void add(Movement other) {
            add(other.debit, other.credit);
        }

        private BigDecimal net() {
            return debit.subtract(credit);
        }

        private boolean isZero() {
            return debit.signum() == 0 && credit.signum() == 0;
        }
    }

    /** Period, year-to-date and opening accumulators for an account subtree. */
    private static final class Totals {
        private final Movement period = new Movement();
        private final Movement yearToDate = new Movement();
        private final Movement opening = new Movement();

        private void add(Totals other) {
            period.add(other.period);
            yearToDate.add(other.yearToDate);
            opening.add(other.opening);
        }

        private Movement accumulated() {
            Movement accumulated = new Movement();
            accumulated.add(opening);
            accumulated.add(yearToDate);
            return accumulated;
        }

        private boolean hasMovements() {
            return !period.isZero() || !yearToDate.isZero() || !opening.isZero();
        }
    }

    /** Trial Balance row. */
    public record TrialBalanceRow(String accountCode, String accountName, AccountType accountType,
                                  BigDecimal totalDebit, BigDecimal totalCredit, BigDecimal netBalance) {
    }

    /**
     * Official Balance de Comprobación de Saldos.
     *
     * @param periodStart             first day of the period column
     * @param periodEnd               last day of the period column
     * @param fiscalYearStart         first day of the accumulated column
     * @param lines                   accounts with period or accumulated movements
     * @param totalPeriodDebit        period debit total
     * @param totalPeriodCredit       period credit total
     * @param totalAccumulatedDebit   accumulated debit total
     * @param totalAccumulatedCredit  accumulated credit total
     */
    public record TrialBalanceReport(LocalDate periodStart, LocalDate periodEnd,
                                     LocalDate fiscalYearStart, List<TrialBalanceLine> lines,
                                     BigDecimal totalPeriodDebit, BigDecimal totalPeriodCredit,
                                     BigDecimal totalAccumulatedDebit,
                                     BigDecimal totalAccumulatedCredit) {
        public TrialBalanceReport {
            lines = List.copyOf(lines);
        }
    }

    /**
     * One account of the official trial balance. Amounts are already split by
     * side: a positive net movement fills the debit component and a negative
     * one fills the credit component.
     */
    public record TrialBalanceLine(String accountCode, String accountName, AccountType accountType,
                                   BigDecimal periodDebit, BigDecimal periodCredit,
                                   BigDecimal accumulatedDebit, BigDecimal accumulatedCredit,
                                   BigDecimal periodNet, BigDecimal accumulatedNet) {
    }

    /** One account of the official Estado de Rendimiento Financiero. */
    public record IncomeStatementLine(String accountCode, String accountName, AccountType accountType,
                                      BigDecimal periodAmount, BigDecimal accumulatedAmount) {
    }

    /**
     * Official Estado de Rendimiento Financiero.
     *
     * @param periodStart                 first day of the period column
     * @param periodEnd                   last day of the period column
     * @param fiscalYearStart             first day of the accumulated column
     * @param revenueLines                revenue accounts with movements
     * @param expenseLines                expense accounts with movements
     * @param totalRevenuePeriod          revenue subtotal for the period
     * @param totalRevenueAccumulated     revenue subtotal for the fiscal year
     * @param totalExpensePeriod          expense subtotal for the period
     * @param totalExpenseAccumulated     expense subtotal for the fiscal year
     * @param resultPeriod                revenue minus expense for the period
     * @param resultAccumulated           revenue minus expense for the fiscal year
     */
    public record IncomeStatementReport(LocalDate periodStart, LocalDate periodEnd,
                                        LocalDate fiscalYearStart,
                                        List<IncomeStatementLine> revenueLines,
                                        List<IncomeStatementLine> expenseLines,
                                        BigDecimal totalRevenuePeriod,
                                        BigDecimal totalRevenueAccumulated,
                                        BigDecimal totalExpensePeriod,
                                        BigDecimal totalExpenseAccumulated,
                                        BigDecimal resultPeriod,
                                        BigDecimal resultAccumulated) {
        public IncomeStatementReport {
            revenueLines = List.copyOf(revenueLines);
            expenseLines = List.copyOf(expenseLines);
        }
    }

    /** General Ledger line. */
    public record LedgerLine(Long transactionId, String voucherNumber, LocalDate date, String description,
                             BigDecimal debit, BigDecimal credit, BigDecimal runningBalance) {
    }

    /** General Ledger of one account. */
    public record GeneralLedger(Long accountId, String accountCode, String accountName,
                                BigDecimal openingBalance, List<LedgerLine> lines, BigDecimal closingBalance) {
    }

    /** Entry within a voucher. */
    public record VoucherEntryLine(String accountCode, String accountName,
                                   BigDecimal debit, BigDecimal credit) {
    }

    /** Voucher in the history file. */
    public record VoucherRecord(Long transactionId, String voucherNumber, LocalDate date, String description,
                                List<VoucherEntryLine> entries, BigDecimal totalDebit, BigDecimal totalCredit) {
    }
}

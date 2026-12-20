package com.econovafx.modules.accounting.service;

import com.econovafx.modules.accounting.model.*;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.FinancialStatementModelRepository;
import com.econovafx.modules.accounting.repository.FinancialStatementRowRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import io.avaje.inject.Component;
import com.econovafx.modules.core.security.RequiresTenant;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service for generating Financial Statements (Balance Sheet, Income Statement)
 */
@Component
@RequiresTenant
public class FinancialStatementService {

    private static final Logger logger = LoggerFactory.getLogger(FinancialStatementService.class);

    private final FinancialStatementModelRepository modelRepository;
    private final FinancialStatementRowRepository rowRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    @Inject
    public FinancialStatementService(FinancialStatementModelRepository modelRepository,
                                     FinancialStatementRowRepository rowRepository,
                                     AccountRepository accountRepository,
                                     TransactionRepository transactionRepository) {
        this.modelRepository = modelRepository;
        this.rowRepository = rowRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Generate a financial statement based on a model and date range
     */
    public FinancialStatementResult generateStatement(Long modelId, LocalDate startDate, LocalDate endDate) {
        FinancialStatementModel model = modelRepository.findById(modelId)
                .orElseThrow(() -> new IllegalArgumentException("Model not found: " + modelId));

        List<FinancialStatementRow> rows = new ArrayList<>(rowRepository.findByModelId(modelId));
        rows.sort((r1, r2) -> r1.getRowNumber().compareTo(r2.getRowNumber()));

        List<Account> allAccounts = accountRepository.findAll();
        Map<String, BigDecimal> accountBalances = calculateAccountBalances(allAccounts, startDate, endDate);

        List<StatementRowResult> resultRows = new ArrayList<>();

        for (FinancialStatementRow row : rows) {
            StatementRowResult resultRow = calculateRowValue(row, accountBalances);
            resultRows.add(resultRow);
        }

        FinancialStatementResult result = new FinancialStatementResult();
        result.setModel(model);
        result.setStartDate(startDate);
        result.setEndDate(endDate);
        result.setRows(resultRows);
        result.setGeneratedAt(LocalDate.now());

        logger.info("Financial statement generated: {} for period {} to {}", 
                    model.getName(), startDate, endDate);

        return result;
    }

    /**
     * Calculate account balances for a given period
     * Resolution 340/2004: Filters transactions by date range for accurate period reporting
     */
    private Map<String, BigDecimal> calculateAccountBalances(List<Account> accounts, 
                                                             LocalDate startDate, 
                                                             LocalDate endDate) {
        // Get all posted transactions within the date range
        List<Transaction> transactions = transactionRepository.findByDateRange(startDate, endDate);
        
        // Filter only POSTED transactions (Resolution 340/2004 compliance)
        List<Transaction> postedTransactions = transactions.stream()
                .filter(tx -> TransactionStatus.POSTED.equals(tx.getStatus()))
                .toList();
        
        // Initialize balance map with zero for all accounts
        Map<String, BigDecimal> accountBalances = accounts.stream()
                .collect(Collectors.toMap(
                        Account::getCode,
                        account -> BigDecimal.ZERO
                ));
        
        // Calculate balances from transactions within the period
        for (Transaction transaction : postedTransactions) {
            for (TransactionEntry entry : transaction.getEntries()) {
                Account account = entry.getAccount();
                String accountCode = account.getCode();
                
                if (accountBalances.containsKey(accountCode)) {
                    BigDecimal currentBalance = accountBalances.get(accountCode);
                    AccountType type = account.getType();
                    
                    // Apply debit amounts
                    if (entry.getDebitAmount().compareTo(BigDecimal.ZERO) > 0) {
                        if (type == AccountType.ASSET || type == AccountType.EXPENSE) {
                            accountBalances.put(accountCode, currentBalance.add(entry.getDebitAmount()));
                        } else {
                            accountBalances.put(accountCode, currentBalance.subtract(entry.getDebitAmount()));
                        }
                    }
                    
                    // Apply credit amounts
                    if (entry.getCreditAmount().compareTo(BigDecimal.ZERO) > 0) {
                        if (type == AccountType.LIABILITY || type == AccountType.EQUITY || 
                            type == AccountType.REVENUE) {
                            accountBalances.put(accountCode, currentBalance.add(entry.getCreditAmount()));
                        } else {
                            accountBalances.put(accountCode, currentBalance.subtract(entry.getCreditAmount()));
                        }
                    }
                }
            }
        }
        
        logger.debug("Calculated balances for {} accounts from {} transactions in period {} to {}", 
                     accountBalances.size(), postedTransactions.size(), startDate, endDate);
        
        return accountBalances;
    }

    /**
     * Calculate the value for a specific row based on account patterns
     */
    private StatementRowResult calculateRowValue(FinancialStatementRow row,
                                                  Map<String, BigDecimal> accountBalances) {
        StatementRowResult result = new StatementRowResult();
        result.setRowNumber(row.getRowNumber());
        result.setLabel(row.getLabel());
        result.setRowType(row.getRowType());
        result.setIndentLevel(row.getIndentLevel());
        result.setIsBold(row.getIsBold());
        result.setIsItalic(row.getIsItalic());

        if (row.getAccountCodesPattern() != null && !row.getAccountCodesPattern().isEmpty()) {
            BigDecimal total = BigDecimal.ZERO;
            Set<String> matchedCodes = new HashSet<>();
            String[] patterns = row.getAccountCodesPattern().split(",");

            for (String pattern : patterns) {
                String cleanPattern = pattern.trim();

                for (Map.Entry<String, BigDecimal> entry : accountBalances.entrySet()) {
                    if (matchesPattern(entry.getKey(), cleanPattern) && matchedCodes.add(entry.getKey())) {
                        BigDecimal value = entry.getValue().multiply(
                                BigDecimal.valueOf(row.getSignMultiplier()));
                        total = total.add(value);
                    }
                }
            }

            result.setValue(total);
        } else {
            result.setValue(BigDecimal.ZERO);
        }

        return result;
    }

    /**
     * Check if an account code matches a pattern. Only {@code *} is a wildcard;
     * every other character is literal, so a dot in a code such as {@code 1.01.*}
     * does not accidentally match a different segment.
     */
    private boolean matchesPattern(String accountCode, String pattern) {
        if (accountCode == null || pattern == null || pattern.isEmpty()) {
            return false;
        }
        String[] parts = pattern.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append(".*");
            }
            regex.append(Pattern.quote(parts[i]));
        }
        return accountCode.matches(regex.toString());
    }

    /**
     * Result class for financial statement generation
     */
    public static class FinancialStatementResult {
        private FinancialStatementModel model;
        private LocalDate startDate;
        private LocalDate endDate;
        private List<StatementRowResult> rows;
        private LocalDate generatedAt;

        // Getters and Setters
        public FinancialStatementModel getModel() { return model; }
        public void setModel(FinancialStatementModel model) { this.model = model; }

        public LocalDate getStartDate() { return startDate; }
        public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

        public LocalDate getEndDate() { return endDate; }
        public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

        public List<StatementRowResult> getRows() { return rows; }
        public void setRows(List<StatementRowResult> rows) { this.rows = rows; }

        public LocalDate getGeneratedAt() { return generatedAt; }
        public void setGeneratedAt(LocalDate generatedAt) { this.generatedAt = generatedAt; }
    }

    /**
     * Result class for individual row calculation
     */
    public static class StatementRowResult {
        private Integer rowNumber;
        private String label;
        private FinancialStatementRow.RowType rowType;
        private BigDecimal value;
        private Integer indentLevel;
        private Boolean isBold;
        private Boolean isItalic;

        // Getters and Setters
        public Integer getRowNumber() { return rowNumber; }
        public void setRowNumber(Integer rowNumber) { this.rowNumber = rowNumber; }

        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }

        public FinancialStatementRow.RowType getRowType() { return rowType; }
        public void setRowType(FinancialStatementRow.RowType rowType) { this.rowType = rowType; }

        public BigDecimal getValue() { return value; }
        public void setValue(BigDecimal value) { this.value = value; }

        public Integer getIndentLevel() { return indentLevel; }
        public void setIndentLevel(Integer indentLevel) { this.indentLevel = indentLevel; }

        public Boolean getIsBold() { return isBold; }
        public void setIsBold(Boolean bold) { isBold = bold; }

        public Boolean getIsItalic() { return isItalic; }
        public void setIsItalic(Boolean italic) { isItalic = italic; }
    }
}

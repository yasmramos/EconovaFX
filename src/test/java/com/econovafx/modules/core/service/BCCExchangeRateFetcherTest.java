package com.econovafx.modules.core.service;

import com.econovafx.modules.core.model.ExchangeRate;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BCCExchangeRateFetcherTest {

    private final BCCExchangeRateFetcher fetcher = new BCCExchangeRateFetcher();

    @SuppressWarnings("unchecked")
    private List<BCCExchangeRateFetcher.BCCRate> parse(Document document) throws Exception {
        Method method = BCCExchangeRateFetcher.class.getDeclaredMethod("parseRatesFromDocument", Document.class);
        method.setAccessible(true);
        return (List<BCCExchangeRateFetcher.BCCRate>) method.invoke(fetcher, document);
    }

    @Test
    void parsesTableRowsForEverySupportedCurrency() throws Exception {
        String html = """
                <html><body><table>
                  <tr><th>Moneda</th><th>Tasa</th></tr>
                  <tr><td>Dolar Estadounidense</td><td>24.00</td></tr>
                  <tr><td>Euro</td><td>0,92</td></tr>
                  <tr><td>Libra Esterlina</td><td>1.25</td></tr>
                  <tr><td>Franco Suizo</td><td>1.10</td></tr>
                  <tr><td>Yen Japones</td><td>0.16</td></tr>
                  <tr><td>Yuan Chino</td><td>3.30</td></tr>
                  <tr><td>Peso Mexicano</td><td>1.20</td></tr>
                  <tr><td>CAD</td><td>17.50</td></tr>
                </table></body></html>
                """;

        List<BCCExchangeRateFetcher.BCCRate> rates = parse(Jsoup.parse(html));

        assertEquals(8, rates.size());
        assertRate(rates, "USD", "24.00", "$");
        assertRate(rates, "EUR", "0.92", "€");
        assertRate(rates, "GBP", "1.25", "£");
        assertRate(rates, "CHF", "1.10", "Fr");
        assertRate(rates, "JPY", "0.16", "¥");
        assertRate(rates, "CNY", "3.30", "¥");
        assertRate(rates, "MXN", "1.20", "MX$");
        assertRate(rates, "CAD", "17.50", "C$");

        BCCExchangeRateFetcher.BCCRate usd = rates.get(0);
        assertEquals("Dolar Estadounidense", usd.currencyName());
        assertEquals(LocalDate.now(), usd.date());
        assertEquals("Banco Central de Cuba", usd.source());
        assertEquals(ExchangeRate.RateType.OFICIAL, usd.rateType());
    }

    @Test
    void skipsRowsWithoutCurrencyOrValidPositiveRate() throws Exception {
        String html = """
                <table>
                  <tr><td>Moneda Rara</td><td>1.00</td></tr>
                  <tr><td>Euro</td><td>0</td></tr>
                  <tr><td>Euro</td><td>no es un numero</td></tr>
                  <tr><td>Solo una celda</td></tr>
                </table>
                """;

        assertTrue(parse(Jsoup.parse(html)).isEmpty());
    }

    @Test
    void fallsBackToAlternativeSelectorsWhenThereIsNoTable() throws Exception {
        String html = """
                <html><body>
                  <div class="exchange-rate">USD 24.00</div>
                  <div class="currency-rate">EUR 0.92</div>
                  <div class="rate">GBP 1.25</div>
                  <div class="rate">sin moneda 5.00</div>
                </body></html>
                """;

        List<BCCExchangeRateFetcher.BCCRate> rates = parse(Jsoup.parse(html));

        assertEquals(3, rates.size());
        assertRate(rates, "USD", "24.00", "$");
        assertRate(rates, "EUR", "0.92", "€");
        assertRate(rates, "GBP", "1.25", "£");
        assertTrue(rates.stream().allMatch(rate -> "Banco Central de Cuba".equals(rate.source())));
    }

    @Test
    void parsesManualTextAndUnknownCurrencyReturnsNull() throws Exception {
        Method manual = BCCExchangeRateFetcher.class.getDeclaredMethod("parseManualText", String.class);
        manual.setAccessible(true);

        BCCExchangeRateFetcher.BCCRate chf = (BCCExchangeRateFetcher.BCCRate) manual.invoke(fetcher, "CHF 1,10");
        assertNotNull(chf);
        assertEquals("CHF", chf.currencyCode());
        assertEquals("Franco Suizo", chf.currencyName());
        assertEquals(0, new BigDecimal("1.10").compareTo(chf.rate()));

        assertNull(manual.invoke(fetcher, "Moneda desconocida 1.00"));
        assertNull(manual.invoke(fetcher, "USD sin numero"));
    }

    @Test
    void extractRateReadsTheSecondOrThirdCell() throws Exception {
        Method extract = BCCExchangeRateFetcher.class.getDeclaredMethod("extractRate", org.jsoup.select.Elements.class);
        extract.setAccessible(true);

        assertEquals(0, new BigDecimal("12.50").compareTo(
                (BigDecimal) extract.invoke(fetcher, Jsoup.parse("<table><tr><td>USD</td><td>$12.50</td></tr></table>").select("td"))));
        assertEquals(0, new BigDecimal("9.75").compareTo(
                (BigDecimal) extract.invoke(fetcher, Jsoup.parse("<table><tr><td>USD</td><td>n/a</td><td>9,75</td></tr></table>").select("td"))));
        assertNull(extract.invoke(fetcher, Jsoup.parse("<table><tr><td>USD</td><td>n/a</td></tr></table>").select("td")));
    }

    private void assertRate(List<BCCExchangeRateFetcher.BCCRate> rates, String code, String amount, String symbol) {
        BCCExchangeRateFetcher.BCCRate rate = rates.stream()
                .filter(candidate -> code.equals(candidate.currencyCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing currency " + code));
        assertEquals(0, new BigDecimal(amount).compareTo(rate.rate()));
        assertEquals(symbol, rate.symbol());
    }
}

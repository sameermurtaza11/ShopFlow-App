# 06 — Financial Engine

## 1. Currency Representation (`MoneyUtils.kt`)

All monetary amounts are stored and computed in **exact integer minor units (`Long` paisa)** where `1 PKR = 100 paisa`. Floating-point arithmetic (`Double`/`Float`) is avoided in core calculations; division and rounding use `BigDecimal` with `RoundingMode.HALF_UP`.

- `parsePkrToPaisa(input)` (`MoneyUtils.kt:57-66`): Strips `,`, `Rs.`, `Rs`, multiplies by `100`, rounds `HALF_UP`, returns `longValueExact()` (returns `null` on invalid input, `0L` on empty string).
- `formatPkr(paisa, includeSymbol)` (`MoneyUtils.kt:18-30`): Whole rupees formatted `#,##0`, fractional paisa formatted `#,##0.00`.
- `formatCompactPkr(paisa)` (`MoneyUtils.kt:32-47`): Uses `M` ≥ 1,000,000 PKR, `K` ≥ 100,000 PKR.
- `applyBps(amountPaisa, bps)` (`MoneyUtils.kt:85-91`): `amountPaisa * bps / 10_000` (`HALF_UP`).

---

## 2. Core Financial Calculations & Formulas

| # | Calculation | Formula / Logic | Code Location | Status / Edge Cases |
|---|---|---|---|---|
| 1 | Line subtotal (sale) | `unitPricePaisa * qty - lineDiscountPaisa` | `ShopFlowRepository.kt:595` (`completeSale`) | UI sends `0L` line discount. |
| 2 | Order subtotal | `sum(lineTotals)` | `completeSale` | Exact `Long` sum. |
| 3 | Order tax | `MoneyUtils.applyBps(afterDiscount, defaultTaxRateBps)` | `SalesPosScreens.kt` | Applied at POS checkout; `defaultDiscountBps` unused. |
| 4 | Sale total | `(subtotal - orderDiscount + tax).coerceAtLeast(0L)` | `completeSale` | Exact integer. |
| 5 | Sale paid amount | `sum(payments.amountPaisa)` | `completeSale` | Supports multi-account split payments. |
| 6 | Sale balance due | `(totalPaisa - paidPaisa).coerceAtLeast(0L)` | `completeSale` | Posted to `customer_ledger` (`isDebit=true`) if > 0. |
| 7 | Cost of Goods Sold (COGS) | `sum(qty * product.weightedAvgCostPaisa)` at time of sale | `completeSale` | Frozen snapshot on `sale_items.unitCostPaisa`. |
| 8 | Weighted Average Cost (WAC) | `((max(oldStock, 0) * oldAvg) + (addedQty * newUnitCost)) / (max(oldStock, 0) + addedQty)` (`HALF_UP`) | `MoneyUtils.kt:68-83` | Negative `oldStock` clamped to `0` before weighting. |
| 9 | Gross Profit | `totalSalesPaisa - totalCogsPaisa` | `ShopFlowViewModel.kt:138`, `ReportsScreen.kt:48` | COGS basis (not sales minus purchases). |
| 10 | Net Profit Estimate | `grossProfit - sum(expenses where !isVoided)` | `ShopFlowViewModel.kt:138`, `ReportsScreen.kt:50` | Labeled explicitly as "Estimate". |
| 11 | Inventory Valuation | `sum(max(currentStock, 0) * weightedAvgCostPaisa)` | `DashboardMetrics`, `ReportsScreen.kt:51` | Excludes negative stock from asset value. |
| 12 | Customer Running Balance | `prevBalance + amount` (debit) or `prevBalance - amount` (credit/payment) | `ShopFlowRepository.kt:959,999` | Positive = customer owes shop. |
| 13 | Supplier Running Balance | `prevBalance + amount` (payable inc) or `prevBalance - amount` (payment) | `ShopFlowRepository.kt:1052,1083` | Positive = shop owes supplier. |
| 14 | Purchase Total & Payable | `total = max(sum(qty * unitCost) - discount, 0)`; `balanceDue = max(total - paid, 0)` | `PurchaseExpenseScreens.kt:57-61`, `completePurchase:906` | `discount` does not reduce WAC unit cost basis in `completePurchase`. |
| 15 | Account Balance Update | `IN`: `balance + amount`; `OUT`: `balance - amount` | `ShopFlowRepository.kt` | No negative-balance guard on withdrawals/refunds/expenses. |
| 16 | Account Transfers | Paired `TRANSFER_OUT` / `TRANSFER_IN` rows | `transferBetweenAccounts:1255` | Excluded from P&L and revenue/expense totals. |
| 17 | Daily Expected Closing Cash | `openingCash + cashSales + cashReceived + cashDeposits/TransferIn - cashExpenses - cashSupplierPayments - cashWithdrawals/TransferOut` | `BizoraShopOps.kt:295` | **Risk:** Input list comes from `LIMIT 300` query. |
| 18 | Daily Closing Variance | `actualClosingPaisa - expectedClosingPaisa` | `CommercialToolsScreens.kt:57` | `0` = Balanced, `>0` = Over, `<0` = Short. |
| 19 | Void Expense Reversal | Marks `isVoided=true`; adds reversing `IN` transaction to account | `voidExpense:1173` | Excluded from P&L immediately. |
| 20 | Sales Return Refund | `unitRefund = item.lineTotalPaisa / item.qty`; applies to `balanceDue` first, remainder to cash refund | `processSaleReturn:743` | **Multiple edge cases below!** |
| 21 | Customer Merge Recalculation | Replays merged `customer_ledger` sorted by `createdAt ASC, id ASC` | `BizoraShopOps.kt:250` | Updates `runningBalancePaisa` on every row and final balance on target. |
| 22 | Top Payment Method Breakdown | Groups `sale_payments` by `method`; appends `sales.sumOf { it.balanceDuePaisa }` as `"CREDIT"` | `ReportsScreen.kt:66-71` | Exact snapshot from DB. |
| 23 | 7-Day Sales Trend | Filters `sales` by `DateUtils.startOfDay..endOfDay` for last 7 days | `ReportsScreen.kt:54-63` | Uses `SimpleDateFormat` in `DateUtils` (non-thread-safe). |
| 24 | **Purchase Return Adjustment** | *None* | *Not implemented* | Missing entirely. |

---

## 3. Verified Financial Bugs & Accounting Risks

1. **Sales return integer-division truncation (`ShopFlowRepository.kt:743+`):** Refund per unit computes `item.lineTotalPaisa / item.qty`, dropping remainder paisa on uneven discounted lines (e.g., `1000 / 3 = 333` loses 1 paisa per unit).
2. **Sales return ignores order-level discount and tax:** Partial/full returns refund based on `lineTotalPaisa` without apportioning `sale.discountPaisa` or `sale.taxPaisa`.
3. **Sales return mutates historical `SaleEntity`:** Reduces `sale.totalPaisa` and `sale.totalCogsPaisa` directly rather than keeping original gross invoice totals immutable and offsetting via return totals.
4. **Sales return `totalPurchasesPaisa` mismatch:** Does not decrement `CustomerEntity.totalPurchasesPaisa`, skewing `ReportsScreen` "Top Customers".
5. **Sales return `returnNumber` collision risk:** `"RET-${sale.invoiceNumber}-${System.currentTimeMillis() % 1000}"` can collide if two returns occur within the same millisecond window across runs/mod 1000.
6. **Sales return missing cash account silently drops refund ledger row:** When `refundToAccountId` is null, cash refund still reduces `sale.paidPaisa` without posting an `AccountTransactionEntity`.
7. **Unbounded negative account balances:** Refunds, withdrawals, expenses, and supplier payments subtract `amountPaisa` without guarding against negative drawer balances.
8. **Purchase discount not reflected in WAC:** Weighted-average cost uses line `unitCostPaisa` directly without apportioning invoice-level `discountPaisa`.
9. **Purchase invoice counter increments on custom numbers:** `completePurchase` increments `business.nextPurchaseNumber` even if the user provided a custom supplier invoice number, and fails with a raw SQLite unique-constraint error if a duplicate invoice number is entered.
10. **Daily closing truncation (`LIMIT 300`):** Once the store exceeds 300 cumulative account transactions, `computeDailyClosing` omits older transactions from the day or opening-balance calculation.
11. **Thread-safety in `DateUtils`:** Static `SimpleDateFormat` instances (`DateUtils.kt`) are not thread-safe under concurrent Compose/coroutine calls.

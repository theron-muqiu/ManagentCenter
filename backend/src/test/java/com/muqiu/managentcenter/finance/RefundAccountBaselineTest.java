package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.finance.dto.CreateRefundRequest;
import com.muqiu.managentcenter.finance.repository.*;
import com.muqiu.managentcenter.finance.service.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** 退款不可进入到账账户初始余额时间之前，导入与手工共用同一内核。 */
class RefundAccountBaselineTest {
    @Test
    void refundBeforeReceivingAccountBaselineHasNoPostingSideEffects() {
        var accounts = mock(FinanceAccountService.class);
        var transactions = mock(FinanceTransactionRepository.class);
        var entries = mock(FinanceEntryRepository.class);
        var original = mock(FinanceTransactionRepository.Row.class);
        when(original.transactionType()).thenReturn(1);
        when(transactions.find(1, 7)).thenReturn(original);
        when(accounts.requireEnabledAccount(1, 8)).thenReturn(new FinanceAccountRepository.AccountRow(
                8, "synthetic", 0, BigDecimal.ZERO, LocalDateTime.parse("2024-02-01T00:00:00"),
                null, null, 0, null, 1, 0, BigDecimal.ZERO));
        var service = new FinanceTransactionService(mock(com.muqiu.managentcenter.common.privacy.PrivacyCipher.class),
                mock(FinanceBookService.class), accounts,
                mock(FinanceCategoryService.class), mock(FinanceCategoryRepository.class),
                mock(FinanceAccountRepository.class), mock(FinanceBookRepository.class), transactions, entries,
                mock(TransactionEntryBuilder.class));
        var book = new BookContext(1, "synthetic", "CNY", "UTC", ZoneId.of("UTC"));
        assertThatThrownBy(() -> service.createRefund(book, 7,
                new CreateRefundRequest("synthetic-refund", "12.00", "8", "2024-01-15T00:00:00Z", null)))
                .isInstanceOf(ApiException.class).extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.RECORD_TIME_INVALID);
        verifyNoInteractions(entries);
        verify(transactions, never()).lockVersion(anyLong(), anyLong());
    }
}

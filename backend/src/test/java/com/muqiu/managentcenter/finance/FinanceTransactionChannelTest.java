package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.enums.finance.CategoryType;
import com.muqiu.managentcenter.common.privacy.PrivacyCipher;
import com.muqiu.managentcenter.common.privacy.PrivacyKeyProvider;
import com.muqiu.managentcenter.finance.dto.CreateTransactionRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransferRequest;
import com.muqiu.managentcenter.finance.repository.FinanceAccountRepository;
import com.muqiu.managentcenter.finance.repository.FinanceBookRepository;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceChannelRepository;
import com.muqiu.managentcenter.finance.repository.FinanceEntryRepository;
import com.muqiu.managentcenter.finance.repository.FinanceTransactionRepository;
import com.muqiu.managentcenter.finance.service.BookContext;
import com.muqiu.managentcenter.finance.service.FinanceAccountService;
import com.muqiu.managentcenter.finance.service.FinanceBookService;
import com.muqiu.managentcenter.finance.service.FinanceCategoryService;
import com.muqiu.managentcenter.finance.service.FinanceChannelService;
import com.muqiu.managentcenter.finance.service.FinanceTransactionService;
import com.muqiu.managentcenter.finance.service.TransactionEntryBuilder;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinanceTransactionChannelTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void expenseRequiresEnabledChannelAllowsNullMerchantAndNegativeBalance() {
        var cipher = new PrivacyCipher(new PrivacyKeyProvider("dev", KEY, KEY));
        var bookService = mock(FinanceBookService.class);
        var accountService = mock(FinanceAccountService.class);
        var categoryService = mock(FinanceCategoryService.class);
        var categoryRepo = mock(FinanceCategoryRepository.class);
        var accountRepo = mock(FinanceAccountRepository.class);
        var bookRepo = mock(FinanceBookRepository.class);
        var txRepo = mock(FinanceTransactionRepository.class);
        var entryRepo = mock(FinanceEntryRepository.class);
        var channelService = mock(FinanceChannelService.class);

        var service = new FinanceTransactionService(cipher, bookService, accountService, categoryService,
                categoryRepo, accountRepo, bookRepo, txRepo, entryRepo, new TransactionEntryBuilder(), channelService);

        var book = new BookContext(1L, "个人账本", "CNY", "Asia/Shanghai", ZoneId.of("Asia/Shanghai"));
        when(channelService.requireEnabled(1L, 99L)).thenThrow(new ApiException(ErrorCode.CONFLICT));

        assertThatThrownBy(() -> service.createIncomeOrExpense(book, new CreateTransactionRequest(
                "req-bad-ch", 1, "50.00", "10", "1", "99", "2026-12-01T04:00:00Z", null, "咖啡")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).error())
                .isEqualTo(ErrorCode.CONFLICT);

        when(channelService.requireEnabled(1L, 2L))
                .thenReturn(new FinanceChannelRepository.ChannelRow(2L, 1L, "支付宝", "alipay", "#3B82F6", 20, true, 1, 0L));
        when(txRepo.nextTransactionNo(eq(1L), any())).thenReturn("TX20261208000001");
        when(txRepo.insert(eq(1L), eq("TX20261208000001"), eq(1), eq(new BigDecimal("50.00")),
                eq(10L), eq(1L), isNull(), eq(2L), isNull(), any(LocalDateTime.class),
                isNull(), any(byte[].class), eq(0), eq("req-ok")))
                .thenReturn(100L);
        when(accountService.currentBalance(1L, 1L)).thenReturn(new BigDecimal("-50.00"));
        when(txRepo.find(1L, 100L)).thenReturn(new FinanceTransactionRepository.Row(
                100L, 1L, "TX20261208000001", 1, new BigDecimal("50.00"), 10L, 1L, null, 2L, null,
                LocalDateTime.of(2026, 12, 1, 4, 0), null, null, 0, 0L, null,
                "咖啡", 5L, "餐饮", "A银行卡", null, "支付宝", "req-ok", null,
                cipher.encrypt("咖啡", "1|transaction|req-ok")));

        var view = service.createIncomeOrExpense(book, new CreateTransactionRequest(
                "req-ok", 1, "50.00", "10", "1", "2", "2026-12-01T04:00:00Z", null, "咖啡"));

        assertThat(view.channelId()).isEqualTo("2");
        assertThat(view.channelName()).isEqualTo("支付宝");
        assertThat(view.merchant()).isNull();
        assertThat(view.remark()).isEqualTo("咖啡");
        assertThat(view.negativeBalanceWarning()).isTrue();
        verify(categoryService, org.mockito.Mockito.times(2)).requireUsableCategory(1L, 10L, CategoryType.EXPENSE);
        verify(channelService).requireEnabled(1L, 2L);
    }

    @Test
    void transferClearsChannelAndCategoryAndRejectsSameAccount() {
        var cipher = new PrivacyCipher(new PrivacyKeyProvider("dev", KEY, KEY));
        var bookService = mock(FinanceBookService.class);
        var accountService = mock(FinanceAccountService.class);
        var categoryService = mock(FinanceCategoryService.class);
        var categoryRepo = mock(FinanceCategoryRepository.class);
        var accountRepo = mock(FinanceAccountRepository.class);
        var bookRepo = mock(FinanceBookRepository.class);
        var txRepo = mock(FinanceTransactionRepository.class);
        var entryRepo = mock(FinanceEntryRepository.class);
        var channelService = mock(FinanceChannelService.class);

        var service = new FinanceTransactionService(cipher, bookService, accountService, categoryService,
                categoryRepo, accountRepo, bookRepo, txRepo, entryRepo, new TransactionEntryBuilder(), channelService);

        var book = new BookContext(1L, "个人账本", "CNY", "Asia/Shanghai", ZoneId.of("Asia/Shanghai"));
        assertThatThrownBy(() -> service.createTransfer(book, new CreateTransferRequest(
                "req-same", "100.00", "1", "1", "2026-12-01T04:00:00Z", "互转")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).error())
                .isEqualTo(ErrorCode.TRANSFER_ACCOUNT_INVALID);

        when(txRepo.nextTransactionNo(eq(1L), any())).thenReturn("TX20261208000002");
        when(txRepo.insert(eq(1L), eq("TX20261208000002"), eq(2), eq(new BigDecimal("100.00")),
                isNull(), eq(1L), eq(2L), isNull(), isNull(), any(LocalDateTime.class),
                isNull(), any(byte[].class), eq(0), eq("req-xfer")))
                .thenReturn(101L);
        when(accountService.currentBalance(eq(1L), anyLong())).thenReturn(BigDecimal.ZERO);
        when(txRepo.find(1L, 101L)).thenReturn(new FinanceTransactionRepository.Row(
                101L, 1L, "TX20261208000002", 2, new BigDecimal("100.00"), null, 1L, 2L, null, null,
                LocalDateTime.of(2026, 12, 1, 4, 0), null, null, 0, 0L, null,
                null, null, null, "A银行卡", "微信钱包", null, "req-xfer", null,
                cipher.encrypt("充值微信", "1|transaction|req-xfer")));

        var view = service.createTransfer(book, new CreateTransferRequest(
                "req-xfer", "100.00", "1", "2", "2026-12-01T04:00:00Z", "充值微信"));
        assertThat(view.type()).isEqualTo(2);
        assertThat(view.channelId()).isNull();
        assertThat(view.categoryId()).isNull();
    }
}

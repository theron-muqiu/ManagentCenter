package com.muqiu.managentcenter.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.finance.dto.CreateChannelRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateChannelRequest;
import com.muqiu.managentcenter.finance.repository.FinanceChannelRepository;
import com.muqiu.managentcenter.finance.service.BookContext;
import com.muqiu.managentcenter.finance.service.FinanceBookService;
import com.muqiu.managentcenter.finance.service.FinanceChannelService;
import com.muqiu.managentcenter.finance.service.FinanceSupport;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class FinanceChannelServiceTest {

    @Test
    void negativeOpeningBalanceIsAllowed() {
        assertThat(FinanceSupport.requireOpeningBalance("-1250.50")).isEqualByComparingTo(new BigDecimal("-1250.50"));
        assertThat(FinanceSupport.requireOpeningBalance("0")).isEqualByComparingTo(BigDecimal.ZERO);
        assertThatThrownBy(() -> FinanceSupport.requireOpeningBalance("-100000000.00"))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.AMOUNT_INVALID);
    }

    @Test
    void channelListAutoSeedsDefaultsAndSupportsCrud() {
        FinanceBookService bookService = mock(FinanceBookService.class);
        FinanceChannelRepository repo = mock(FinanceChannelRepository.class);
        FinanceChannelService service = new FinanceChannelService(bookService, repo);

        BookContext book = new BookContext(1L, "个人账本", "CNY", "Asia/Shanghai", ZoneId.of("Asia/Shanghai"));
        when(bookService.currentBook()).thenReturn(book);
        when(repo.listByBook(1L, null))
                .thenReturn(List.of())
                .thenReturn(List.of(new FinanceChannelRepository.ChannelRow(10L, 1L, "微信", "wechat", "#22C55E", 10, true, 1, 0L)));

        var list = service.list(null);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).name()).isEqualTo("微信");
        verify(repo).insertDefaults(1L);

        when(repo.insert(eq(1L), eq("云闪付"), eq("card"), eq("#3B82F6"), eq(40))).thenReturn(11L);
        when(repo.find(1L, 11L)).thenReturn(
                new FinanceChannelRepository.ChannelRow(11L, 1L, "云闪付", "card", "#3B82F6", 40, false, 1, 0L));
        var created = service.create(new CreateChannelRequest(" 云闪付 ", "card", "#3B82F6", 40));
        assertThat(created.id()).isEqualTo("11");

        when(repo.insert(eq(1L), eq("微信"), anyString(), anyString(), anyInt()))
                .thenThrow(new DuplicateKeyException("dup"));
        assertThatThrownBy(() -> service.create(new CreateChannelRequest("微信", "w", "#000", 1)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.CONFLICT);

        when(repo.update(1L, 11L, "云闪付新版", null, null, 50, 0L)).thenReturn(0);
        assertThatThrownBy(() -> service.update(11L, new UpdateChannelRequest("云闪付新版", null, null, 50, "0")))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.CONFLICT);

        when(repo.updateStatus(anyLong(), anyLong(), anyInt(), anyLong())).thenReturn(1);
        when(repo.find(1L, 11L)).thenReturn(
                new FinanceChannelRepository.ChannelRow(11L, 1L, "云闪付", "card", "#3B82F6", 40, false, 0, 1L));
        var disabled = service.changeStatus(11L, new StatusRequest("0", 0));
        assertThat(disabled.status()).isEqualTo(0);
        assertThatThrownBy(() -> service.requireEnabled(1L, 11L))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).error())
                .isEqualTo(ErrorCode.CONFLICT);
    }
}

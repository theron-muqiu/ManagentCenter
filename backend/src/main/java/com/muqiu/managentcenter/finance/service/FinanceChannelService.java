package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.common.enums.finance.EnableStatus;
import com.muqiu.managentcenter.finance.dto.CreateChannelRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateChannelRequest;
import com.muqiu.managentcenter.finance.repository.FinanceChannelRepository;
import com.muqiu.managentcenter.finance.vo.ChannelView;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 支付渠道业务：默认预置微信/支付宝/线下，支持自定义维护与启停。 */
@Service
public class FinanceChannelService {
    /** 渠道名称长度上限。 */
    private static final int NAME_MAX_LENGTH = 32;
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceChannelService.class);

    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 支付渠道仓储。 */
    private final FinanceChannelRepository channels;

    /** 注入依赖。 */
    public FinanceChannelService(FinanceBookService bookService, FinanceChannelRepository channels) {
        this.bookService = bookService;
        this.channels = channels;
    }

    /** 查询当前账本支付渠道列表；空表时自动补齐默认渠道。 */
    public List<ChannelView> list(Integer status) {
        BookContext book = bookService.currentBook();
        List<FinanceChannelRepository.ChannelRow> rows = channels.listByBook(book.id(), status);
        if (status == null && rows.isEmpty()) {
            channels.insertDefaults(book.id());
            rows = channels.listByBook(book.id(), null);
        }
        return rows.stream().map(this::toView).toList();
    }

    /** 新增自定义支付渠道。 */
    @Transactional
    public ChannelView create(CreateChannelRequest request) {
        BookContext book = bookService.currentBook();
        String name = FinanceSupport.requireName(request.name(), NAME_MAX_LENGTH);
        String icon = FinanceSupport.optionalText(request.icon(), 64);
        String color = FinanceSupport.optionalText(request.color(), 20);
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        long id;
        try {
            id = channels.insert(book.id(), name, icon, color, sortOrder);
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        log.info("[记账] 新增支付渠道完成 bookId={} channelId={}", book.id(), id);
        return toView(channels.find(book.id(), id));
    }

    /** 修改支付渠道。 */
    @Transactional
    public ChannelView update(long id, UpdateChannelRequest request) {
        BookContext book = bookService.currentBook();
        FinanceChannelRepository.ChannelRow current = channels.find(book.id(), id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        String name = FinanceSupport.requireName(request.name(), NAME_MAX_LENGTH);
        String icon = FinanceSupport.optionalText(request.icon(), 64);
        String color = FinanceSupport.optionalText(request.color(), 20);
        long version = Long.parseLong(request.version());
        try {
            int updated = channels.update(book.id(), id, name, icon, color, request.sortOrder(), version);
            if (updated == 0) {
                throw new ApiException(ErrorCode.CONFLICT);
            }
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        log.info("[记账] 修改支付渠道完成 bookId={} channelId={}", book.id(), id);
        return toView(channels.find(book.id(), id));
    }

    /** 启用或停用支付渠道。 */
    @Transactional
    public ChannelView changeStatus(long id, StatusRequest request) {
        BookContext book = bookService.currentBook();
        FinanceChannelRepository.ChannelRow current = channels.find(book.id(), id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        long version = Long.parseLong(request.version());
        if (current.status() != request.status()) {
            int updated = channels.updateStatus(book.id(), id, request.status(), version);
            if (updated == 0) {
                throw new ApiException(ErrorCode.CONFLICT);
            }
        }
        log.info("[记账] 启停支付渠道完成 bookId={} channelId={} status={}", book.id(), id, request.status());
        return toView(channels.find(book.id(), id));
    }

    /** 校验指定支付渠道存在且处于启用状态。 */
    public FinanceChannelRepository.ChannelRow requireEnabled(long bookId, long id) {
        FinanceChannelRepository.ChannelRow row = channels.find(bookId, id);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (row.status() != EnableStatus.ENABLED.code()) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        return row;
    }

    private ChannelView toView(FinanceChannelRepository.ChannelRow row) {
        return new ChannelView(
                Long.toString(row.id()),
                row.name(),
                row.icon(),
                row.color(),
                row.sortOrder(),
                row.isSystem(),
                row.status(),
                Long.toString(row.version()));
    }
}

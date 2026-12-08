package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.finance.dto.CreateChannelRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateChannelRequest;
import com.muqiu.managentcenter.finance.service.FinanceChannelService;
import com.muqiu.managentcenter.finance.vo.ChannelView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 支付渠道接口，由记账模块权限统一授权。 */
@RestController
@RequestMapping("/api/finance/channels")
public class FinanceChannelController {
    /** 入口日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceChannelController.class);
    /** 渠道业务。 */
    private final FinanceChannelService service;

    /** 注入支付渠道业务。 */
    public FinanceChannelController(FinanceChannelService service) {
        this.service = service;
    }

    /** 查询支付渠道列表。 */
    @GetMapping
    public ApiResponse<List<ChannelView>> list(@RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        log.info("[记账] 查询支付渠道列表 status={}", status);
        return ApiResponse.success(service.list(status));
    }

    /** 新增自定义支付渠道。 */
    @PostMapping
    public ApiResponse<ChannelView> create(@Valid @RequestBody CreateChannelRequest request) {
        log.info("[记账] 新增支付渠道 sortOrder={}", request.sortOrder());
        return ApiResponse.success(service.create(request));
    }

    /** 修改支付渠道。 */
    @PutMapping("/{id}")
    public ApiResponse<ChannelView> update(
            @PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody UpdateChannelRequest request) {
        log.info("[记账] 修改支付渠道 channelId={} version={}", id, request.version());
        return ApiResponse.success(service.update(Long.parseLong(id), request));
    }

    /** 启用或停用支付渠道。 */
    @PutMapping("/{id}/status")
    public ApiResponse<ChannelView> changeStatus(
            @PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody StatusRequest request) {
        log.info("[记账] 启停支付渠道 channelId={} status={} version={}", id, request.status(), request.version());
        return ApiResponse.success(service.changeStatus(Long.parseLong(id), request));
    }
}

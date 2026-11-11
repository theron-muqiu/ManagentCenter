package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.CreateRefundRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransactionRequest;
import com.muqiu.managentcenter.finance.dto.CreateTransferRequest;
import com.muqiu.managentcenter.finance.dto.TransactionQuery;
import com.muqiu.managentcenter.finance.dto.UpdateTransactionRequest;
import com.muqiu.managentcenter.finance.service.FinanceTransactionService;
import com.muqiu.managentcenter.finance.vo.TransactionDetail;
import com.muqiu.managentcenter.finance.vo.TransactionView;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 交易、转账与退款接口。 */
@RestController
@RequestMapping("/api/finance")
public class FinanceTransactionController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceTransactionController.class);
    /** 交易业务。 */ private final FinanceTransactionService service;
    /** 注入交易业务。 */ public FinanceTransactionController(FinanceTransactionService service) { this.service = service; }

    /** 分页查询交易，日志不记录关键词原文。 */
    @GetMapping("/transactions")
    public ApiResponse<PageData<TransactionView>> list(
            @RequestParam(required = false) @Size(max = 7) String month,
            @RequestParam(required = false) @Size(max = 40) String from,
            @RequestParam(required = false) @Size(max = 40) String to,
            @RequestParam(required = false) @Min(0) @Max(4) Integer type,
            @RequestParam(required = false) @Size(max = 19) String categoryId,
            @RequestParam(required = false) @Size(max = 19) String accountId,
            @RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        log.info("[记账] 查询交易 month={} type={} page={} size={} hasKeyword={}",
                month, type, page, size, keyword != null && !keyword.isEmpty());
        return ApiResponse.success(service.list(new TransactionQuery(month, from, to, type, categoryId, accountId,
                keyword, page, size)));
    }

    /** 查询交易详情。 */
    @GetMapping("/transactions/{id}")
    public ApiResponse<TransactionDetail> detail(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id) {
        log.info("[记账] 查询交易详情 transactionId={}", id);
        return ApiResponse.success(service.detail(Long.parseLong(id)));
    }

    /** 新增收入或支出。 */
    @PostMapping("/transactions")
    public ApiResponse<TransactionView> create(@Valid @RequestBody CreateTransactionRequest request) {
        log.info("[记账] 新增收入或支出 type={} hasMerchant={}", request.type(), request.merchant() != null);
        return ApiResponse.success(service.createIncomeOrExpense(request));
    }

    /** 新增转账。 */
    @PostMapping("/transfers")
    public ApiResponse<TransactionView> createTransfer(@Valid @RequestBody CreateTransferRequest request) {
        log.info("[记账] 新增转账");
        return ApiResponse.success(service.createTransfer(request));
    }

    /** 新增退款。 */
    @PostMapping("/transactions/{id}/refunds")
    public ApiResponse<TransactionView> createRefund(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody CreateRefundRequest request) {
        log.info("[记账] 新增退款 originalId={}", id);
        return ApiResponse.success(service.createRefund(Long.parseLong(id), request));
    }

    /** 修改交易，允许变更类型。 */
    @PutMapping("/transactions/{id}")
    public ApiResponse<TransactionView> update(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody UpdateTransactionRequest request) {
        log.info("[记账] 修改交易 transactionId={} targetType={} version={}", id, request.type(), request.version());
        return ApiResponse.success(service.update(Long.parseLong(id), request));
    }

    /** 软删除交易。 */
    @DeleteMapping("/transactions/{id}")
    public ApiResponse<Void> delete(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @RequestParam @Pattern(regexp = "0|[1-9][0-9]*") @Size(max = 19) String version) {
        log.info("[记账] 删除交易 transactionId={} version={}", id, version);
        service.delete(Long.parseLong(id), version);
        return ApiResponse.success(null);
    }
}

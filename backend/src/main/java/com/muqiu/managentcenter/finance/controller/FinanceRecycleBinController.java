package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.service.FinanceTransactionService;
import com.muqiu.managentcenter.finance.vo.RecycleBinItemView;
import com.muqiu.managentcenter.finance.vo.TransactionView;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 回收站接口。 */
@RestController
@RequestMapping("/api/finance/recycle-bin")
public class FinanceRecycleBinController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceRecycleBinController.class);
    /** 交易业务。 */ private final FinanceTransactionService service;
    /** 注入交易业务。 */ public FinanceRecycleBinController(FinanceTransactionService service) { this.service = service; }

    /** 分页查询回收站。 */
    @GetMapping
    public ApiResponse<PageData<RecycleBinItemView>> list(@RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        log.info("[记账] 查询回收站 page={} size={}", page, size);
        return ApiResponse.success(service.recycleBin(page, size));
    }

    /** 恢复已删除交易。 */
    @PostMapping("/{id}/restore")
    public ApiResponse<TransactionView> restore(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id) {
        log.info("[记账] 恢复交易 transactionId={}", id);
        return ApiResponse.success(service.restore(Long.parseLong(id)));
    }
}

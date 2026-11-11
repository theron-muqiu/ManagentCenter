package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.common.PageData;
import com.muqiu.managentcenter.finance.dto.CreateAccountRequest;
import com.muqiu.managentcenter.finance.dto.CreateAdjustmentRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateAccountRequest;
import com.muqiu.managentcenter.finance.service.FinanceAccountService;
import com.muqiu.managentcenter.finance.service.FinanceTransactionService;
import com.muqiu.managentcenter.finance.vo.AccountBalanceView;
import com.muqiu.managentcenter.finance.vo.AccountDetail;
import com.muqiu.managentcenter.finance.vo.AccountEntryView;
import com.muqiu.managentcenter.finance.vo.AccountView;
import com.muqiu.managentcenter.finance.vo.TransactionView;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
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

/** 资金账户接口，全部由记账模块权限统一授权。 */
@RestController
@RequestMapping("/api/finance/accounts")
public class FinanceAccountController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceAccountController.class);
    /** 账户业务。 */ private final FinanceAccountService service;
    /** 交易业务，账户调整与交易共用交易内核。 */ private final FinanceTransactionService transactionService;
    /** 注入账户与交易业务。 */
    public FinanceAccountController(FinanceAccountService service, FinanceTransactionService transactionService) {
        this.service = service;
        this.transactionService = transactionService;
    }

    /** 查询账户列表。 */
    @GetMapping
    public ApiResponse<List<AccountView>> list(@RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        log.info("[记账] 查询账户列表 status={}", status);
        return ApiResponse.success(service.list(status));
    }

    /** 新增账户。 */
    @PostMapping
    public ApiResponse<AccountView> create(@Valid @RequestBody CreateAccountRequest request) {
        log.info("[记账] 新增账户 accountType={} hasRemark={}", request.accountType(), request.remark() != null);
        return ApiResponse.success(service.create(request));
    }

    /** 查询账户详情。 */
    @GetMapping("/{id}")
    public ApiResponse<AccountDetail> detail(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id) {
        log.info("[记账] 查询账户详情 accountId={}", id);
        return ApiResponse.success(service.detail(Long.parseLong(id)));
    }

    /** 修改账户资料。 */
    @PutMapping("/{id}")
    public ApiResponse<AccountView> update(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody UpdateAccountRequest request) {
        log.info("[记账] 修改账户 accountId={} version={}", id, request.version());
        return ApiResponse.success(service.update(Long.parseLong(id), request));
    }

    /** 启用或停用账户。 */
    @PutMapping("/{id}/status")
    public ApiResponse<AccountView> changeStatus(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody StatusRequest request) {
        log.info("[记账] 调整账户状态 accountId={} status={} version={}", id, request.status(), request.version());
        return ApiResponse.success(service.changeStatus(Long.parseLong(id), request));
    }

    /** 删除未被引用的账户。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @RequestParam @Pattern(regexp = "0|[1-9][0-9]*") @Size(max = 19) String version) {
        log.info("[记账] 删除账户 accountId={} version={}", id, version);
        service.delete(Long.parseLong(id), version);
        return ApiResponse.success(null);
    }

    /** 查询账户余额与构成。 */
    @GetMapping("/{id}/balance")
    public ApiResponse<AccountBalanceView> balance(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id) {
        log.info("[记账] 查询账户余额 accountId={}", id);
        return ApiResponse.success(service.balance(Long.parseLong(id)));
    }

    /** 分页查询账户流水。 */
    @GetMapping("/{id}/entries")
    public ApiResponse<PageData<AccountEntryView>> entries(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        log.info("[记账] 查询账户流水 accountId={} page={} size={}", id, page, size);
        return ApiResponse.success(service.entries(Long.parseLong(id), page, size));
    }

    /** 新增账户余额调整。 */
    @PostMapping("/{id}/adjustments")
    public ApiResponse<TransactionView> createAdjustment(
            @PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody CreateAdjustmentRequest request) {
        log.info("[记账] 账户调整 accountId={} direction={}", id, request.direction());
        return ApiResponse.success(transactionService.createAdjustment(Long.parseLong(id), request));
    }
}

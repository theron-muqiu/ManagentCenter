package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.finance.dto.CreateCategoryRequest;
import com.muqiu.managentcenter.finance.dto.SortCategoriesRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateCategoryRequest;
import com.muqiu.managentcenter.finance.service.FinanceCategoryService;
import com.muqiu.managentcenter.finance.vo.CategoryNodeView;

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

/** 收支分类接口。 */
@RestController
@RequestMapping("/api/finance/categories")
public class FinanceCategoryController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceCategoryController.class);
    /** 分类业务。 */ private final FinanceCategoryService service;
    /** 注入分类业务。 */ public FinanceCategoryController(FinanceCategoryService service) { this.service = service; }

    /** 查询分类树。 */
    @GetMapping
    public ApiResponse<List<CategoryNodeView>> tree(@RequestParam(required = false) @Min(0) @Max(1) Integer type,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        log.info("[记账] 查询分类树 type={} status={}", type, status);
        return ApiResponse.success(service.tree(type, status));
    }

    /** 新增分类。 */
    @PostMapping
    public ApiResponse<CategoryNodeView> create(@Valid @RequestBody CreateCategoryRequest request) {
        log.info("[记账] 新增分类 type={} hasParent={}", request.type(), request.parentId() != null);
        return ApiResponse.success(service.create(request));
    }

    /** 分类排序，须提交同级完整集合。 */
    @PostMapping("/sort")
    public ApiResponse<List<CategoryNodeView>> sort(@Valid @RequestBody SortCategoriesRequest request) {
        log.info("[记账] 分类排序 type={} count={}", request.type(), request.orderedIds().size());
        return ApiResponse.success(service.sort(request));
    }

    /** 修改分类资料。 */
    @PutMapping("/{id}")
    public ApiResponse<CategoryNodeView> update(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody UpdateCategoryRequest request) {
        log.info("[记账] 修改分类 categoryId={} version={}", id, request.version());
        return ApiResponse.success(service.update(Long.parseLong(id), request));
    }

    /** 启用或停用分类。 */
    @PutMapping("/{id}/status")
    public ApiResponse<CategoryNodeView> changeStatus(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @Valid @RequestBody StatusRequest request) {
        log.info("[记账] 调整分类状态 categoryId={} status={} version={}", id, request.status(), request.version());
        return ApiResponse.success(service.changeStatus(Long.parseLong(id), request));
    }

    /** 删除未被引用的自定义分类。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable @Pattern(regexp = "[1-9][0-9]*") @Size(max = 19) String id,
            @RequestParam @Pattern(regexp = "0|[1-9][0-9]*") @Size(max = 19) String version) {
        log.info("[记账] 删除分类 categoryId={} version={}", id, version);
        service.delete(Long.parseLong(id), version);
        return ApiResponse.success(null);
    }
}

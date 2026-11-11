package com.muqiu.managentcenter.finance.service;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import com.muqiu.managentcenter.finance.dto.CreateCategoryRequest;
import com.muqiu.managentcenter.finance.dto.SortCategoriesRequest;
import com.muqiu.managentcenter.finance.dto.StatusRequest;
import com.muqiu.managentcenter.finance.dto.UpdateCategoryRequest;
import com.muqiu.managentcenter.finance.enums.CategoryType;
import com.muqiu.managentcenter.finance.enums.EnableStatus;
import com.muqiu.managentcenter.finance.repository.FinanceCategoryRepository;
import com.muqiu.managentcenter.finance.vo.CategoryNodeView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 两级收支分类业务：层级、重名、引用保护与排序。 */
@Service
public class FinanceCategoryService {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceCategoryService.class);
    /** 账本上下文。 */
    private final FinanceBookService bookService;
    /** 分类数据访问。 */
    private final FinanceCategoryRepository categories;

    /** 注入账本与分类依赖。 */
    public FinanceCategoryService(FinanceBookService bookService, FinanceCategoryRepository categories) {
        this.bookService = bookService;
        this.categories = categories;
    }

    /** 查询分类树，一级节点携带二级分类。 */
    @Transactional
    public List<CategoryNodeView> tree(Integer type, Integer status) {
        BookContext book = bookService.currentBook();
        List<FinanceCategoryRepository.CategoryRow> rows = categories.listByBook(book.id(), type, status);
        Map<Long, List<FinanceCategoryRepository.CategoryRow>> children = new LinkedHashMap<>();
        List<FinanceCategoryRepository.CategoryRow> roots = new ArrayList<>();
        for (FinanceCategoryRepository.CategoryRow row : rows) {
            if (row.parentId() == 0L) roots.add(row);
            else children.computeIfAbsent(row.parentId(), key -> new ArrayList<>()).add(row);
        }
        // 过滤状态后子分类可能单独出现，挂到未知父级时按一级展示，避免静默丢弃。
        return roots.stream().map(root -> toNode(root, children.getOrDefault(root.id(), List.of()))).toList();
    }

    /** 新增分类，父级必须是同类型一级分类。 */
    @Transactional
    public CategoryNodeView create(CreateCategoryRequest request) {
        BookContext book = bookService.currentBook();
        CategoryType type = CategoryType.of(request.type());
        long parentId = parseOptionalId(request.parentId());
        if (parentId != 0L) {
            FinanceCategoryRepository.CategoryRow parent = categories.find(book.id(), parentId);
            if (parent == null) throw new ApiException(ErrorCode.NOT_FOUND);
            if (parent.categoryType() != type.code() || parent.parentId() != 0L) {
                throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "父分类必须为同类型的一级分类");
            }
        }
        String name = FinanceSupport.requireName(request.name(), 64);
        long id;
        try {
            id = categories.insert(book.id(), type.code(), parentId, name, request.sortOrder() == null ? 0 : request.sortOrder());
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.CATEGORY_NAME_DUPLICATE);
        }
        log.info("[记账] 新增分类待提交 bookId={} categoryId={} type={} hasParent={}",
                book.id(), id, type.code(), parentId != 0L);
        return toNode(requireRow(book.id(), id), List.of());
    }

    /** 修改分类名称、图标、颜色与排序。 */
    @Transactional
    public CategoryNodeView update(long id, UpdateCategoryRequest request) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(request.version());
        requireRow(book.id(), id);
        String name = FinanceSupport.requireName(request.name(), 64);
        try {
            if (categories.updateWithVersion(book.id(), id, version, name,
                    FinanceSupport.optionalText(request.icon(), 64), FinanceSupport.optionalText(request.color(), 20),
                    request.sortOrder() == null ? 0 : request.sortOrder()) != 1) {
                throw new ApiException(ErrorCode.CONFLICT);
            }
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(ErrorCode.CATEGORY_NAME_DUPLICATE);
        }
        log.info("[记账] 修改分类待提交 bookId={} categoryId={} version={}", book.id(), id, version);
        return toNode(requireRow(book.id(), id), List.of());
    }

    /** 启用或停用分类，历史交易与统计不受影响。 */
    @Transactional
    public CategoryNodeView changeStatus(long id, StatusRequest request) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(request.version());
        EnableStatus status = EnableStatus.of(request.status());
        requireRow(book.id(), id);
        if (categories.updateStatusWithVersion(book.id(), id, version, status.code()) != 1) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        log.info("[记账] 调整分类状态待提交 bookId={} categoryId={} status={}", book.id(), id, status.code());
        return toNode(requireRow(book.id(), id), List.of());
    }

    /** 删除未被引用且非系统预设的分类。 */
    @Transactional
    public void delete(long id, String requestedVersion) {
        BookContext book = bookService.currentBook();
        long version = parseVersion(requestedVersion);
        FinanceCategoryRepository.CategoryRow row = requireRow(book.id(), id);
        if (row.isSystem() == 1) {
            throw new ApiException(ErrorCode.CATEGORY_SYSTEM_PROTECTED);
        }
        if (categories.countChildren(book.id(), id) > 0) {
            throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "该分类下仍有二级分类，请先处理子分类");
        }
        long referenced = categories.countReferencedTransactions(book.id(), id);
        if (referenced > 0) {
            throw new ApiException(ErrorCode.CATEGORY_IN_USE, "该分类已有 " + referenced + " 笔交易使用，可改为停用");
        }
        if (categories.deleteWithVersion(book.id(), id, version) != 1) throw new ApiException(ErrorCode.CONFLICT);
        log.info("[记账] 删除分类待提交 bookId={} categoryId={} version={}", book.id(), id, version);
    }

    /** 整体保存同级分类顺序。 */
    @Transactional
    public List<CategoryNodeView> sort(SortCategoriesRequest request) {
        BookContext book = bookService.currentBook();
        CategoryType type = CategoryType.of(request.type());
        long parentId = parseOptionalId(request.parentId());
        List<Long> desired = new ArrayList<>();
        for (String raw : request.orderedIds()) desired.add(parseId(raw));
        List<Long> current = categories.listByBook(book.id(), type.code(), null).stream()
                .filter(row -> row.parentId() == parentId).map(FinanceCategoryRepository.CategoryRow::id).toList();
        if (current.size() != desired.size() || !new HashSet<>(current).equals(new HashSet<>(desired))) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "排序集合必须为同级分类的完整集合");
        }
        for (int index = 0; index < desired.size(); index++) categories.updateSortOrder(book.id(), desired.get(index), index);
        log.info("[记账] 分类排序待提交 bookId={} type={} count={}", book.id(), type.code(), desired.size());
        return tree(type.code(), null);
    }

    /** 校验分类存在、类型一致且启用，供交易与预算业务复用。 */
    public FinanceCategoryRepository.CategoryRow requireUsableCategory(long bookId, long categoryId, CategoryType expected) {
        FinanceCategoryRepository.CategoryRow row = categories.find(bookId, categoryId);
        if (row == null) throw new ApiException(ErrorCode.NOT_FOUND);
        if (row.categoryType() != expected.code()) {
            throw new ApiException(ErrorCode.FINANCE_RELATION_CONFLICT, "分类方向与交易类型不一致");
        }
        if (row.status() != EnableStatus.ENABLED.code()) throw new ApiException(ErrorCode.FINANCE_TARGET_DISABLED);
        return row;
    }

    /** 校验分类存在且为一级支出分类，供预算业务复用。 */
    public FinanceCategoryRepository.CategoryRow requireTopExpenseCategory(long bookId, long categoryId) {
        FinanceCategoryRepository.CategoryRow row = requireUsableCategory(bookId, categoryId, CategoryType.EXPENSE);
        if (row.parentId() != 0L) throw new ApiException(ErrorCode.BUDGET_CATEGORY_LEVEL_INVALID);
        return row;
    }

    /** 查询分类，不存在或跨账本按数据不存在处理。 */
    public FinanceCategoryRepository.CategoryRow requireRow(long bookId, long categoryId) {
        FinanceCategoryRepository.CategoryRow row = categories.find(bookId, categoryId);
        if (row == null) throw new ApiException(ErrorCode.NOT_FOUND);
        return row;
    }

    /** 查询启用的一级支出分类，供预算与统计复用。 */
    public List<FinanceCategoryRepository.CategoryRow> topExpenseCategories(long bookId) {
        return categories.listByBook(bookId, CategoryType.EXPENSE.code(), null).stream()
                .filter(row -> row.parentId() == 0L).toList();
    }

    /** 解析分类筛选，一级分类包含其全部二级分类。 */
    public List<Long> idsIncludingChildren(long bookId, String rawCategoryId) {
        if (rawCategoryId == null || rawCategoryId.isBlank()) return List.of();
        long categoryId = parseId(rawCategoryId);
        List<Long> ids = new ArrayList<>();
        ids.add(categoryId);
        for (FinanceCategoryRepository.CategoryRow child : categories.listByBook(bookId, null, null)) {
            if (child.parentId() == categoryId) ids.add(child.id());
        }
        return ids;
    }

    /** 转换为对外节点，一级节点装配子分类。 */
    private CategoryNodeView toNode(FinanceCategoryRepository.CategoryRow row,
            List<FinanceCategoryRepository.CategoryRow> children) {
        return new CategoryNodeView(Long.toString(row.id()), row.categoryType(), Long.toString(row.parentId()),
                row.name(), row.icon(), row.color(), row.sortOrder(), row.isSystem(), row.status(),
                Long.toString(row.version()),
                children.stream().map(child -> toNode(child, List.of())).toList());
    }

    /** 解析可选父级标识，缺省为 0。 */
    private long parseOptionalId(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        return parseId(raw);
    }

    /** 解析十进制标识。 */
    private long parseId(String raw) {
        try {
            long value = Long.parseLong(raw.strip());
            if (value < 0) throw new ApiException(ErrorCode.INVALID_INPUT);
            return value;
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** 解析并发修订号。 */
    private long parseVersion(String raw) {
        try {
            return Long.parseLong(raw == null ? "" : raw.strip());
        } catch (NumberFormatException invalid) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }
}

package com.muqiu.managentcenter.finance.repository;

import com.muqiu.managentcenter.finance.constants.FinanceCategoryDefaults;
import com.muqiu.managentcenter.common.enums.finance.CategoryType;
import com.muqiu.managentcenter.common.enums.finance.EnableStatus;

import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 两级分类读写，预设分类仅在账本首次创建时写入。 */
@Repository
public class FinanceCategoryRepository {
    /** 数据访问。 */
    private final JdbcTemplate jdbc;

    /** 注入数据库访问。 */
    public FinanceCategoryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** 分类行。 */
    public record CategoryRow(long id, int categoryType, long parentId, String name, String icon, String color,
            int sortOrder, int isSystem, int status, long version) {}

    /** 按账本查询分类，可按类型与状态过滤。 */
    public List<CategoryRow> listByBook(long bookId, Integer type, Integer status) {
        StringBuilder sql = new StringBuilder(
                "SELECT id,category_type,parent_id,name,icon,color,sort_order,is_system,status,version"
                        + " FROM finance_category WHERE book_id=?");
        var args = new java.util.ArrayList<Object>();
        args.add(bookId);
        if (type != null) { sql.append(" AND category_type=?"); args.add(type); }
        if (status != null) { sql.append(" AND status=?"); args.add(status); }
        sql.append(" ORDER BY category_type, parent_id, sort_order, id");
        return jdbc.query(sql.toString(), (row, index) -> new CategoryRow(row.getLong("id"), row.getInt("category_type"),
                row.getLong("parent_id"), row.getString("name"), row.getString("icon"), row.getString("color"),
                row.getInt("sort_order"), row.getInt("is_system"), row.getInt("status"), row.getLong("version")),
                args.toArray());
    }

    /** 按 ID 查询分类，不存在或不属于本账本时返回 null。 */
    public CategoryRow find(long bookId, long id) {
        List<CategoryRow> rows = jdbc.query("""
                SELECT id,category_type,parent_id,name,icon,color,sort_order,is_system,status,version
                FROM finance_category WHERE book_id=? AND id=?
                """, (row, index) -> new CategoryRow(row.getLong("id"), row.getInt("category_type"),
                row.getLong("parent_id"), row.getString("name"), row.getString("icon"), row.getString("color"),
                row.getInt("sort_order"), row.getInt("is_system"), row.getInt("status"), row.getLong("version")),
                bookId, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 新增分类并返回主键。 */
    public long insert(long bookId, int categoryType, long parentId, String name, int sortOrder) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO finance_category(book_id,category_type,parent_id,name,sort_order,is_system,status,version,created_at,updated_at)
                    VALUES(?,?,?,?,?,0,1,0,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, bookId);
            statement.setInt(2, categoryType);
            statement.setLong(3, parentId);
            statement.setString(4, name);
            statement.setInt(5, sortOrder);
            statement.setObject(6, now);
            statement.setObject(7, now);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    /** 带版本条件更新分类资料，返回影响行数。 */
    public int updateWithVersion(long bookId, long id, long version, String name, String icon, String color, int sortOrder) {
        return jdbc.update("""
                UPDATE finance_category SET name=?,icon=?,color=?,sort_order=?,version=version+1,updated_at=?
                WHERE book_id=? AND id=? AND version=?
                """, name, icon, color, sortOrder, LocalDateTime.now(ZoneOffset.UTC), bookId, id, version);
    }

    /** 带版本条件更新启用状态，返回影响行数。 */
    public int updateStatusWithVersion(long bookId, long id, long version, int status) {
        return jdbc.update("UPDATE finance_category SET status=?,version=version+1,updated_at=? WHERE book_id=? AND id=? AND version=?",
                status, LocalDateTime.now(ZoneOffset.UTC), bookId, id, version);
    }

    /** 带版本条件删除分类，返回影响行数。 */
    public int deleteWithVersion(long bookId, long id, long version) {
        return jdbc.update("DELETE FROM finance_category WHERE book_id=? AND id=? AND version=?", bookId, id, version);
    }

    /** 更新同级排序值。 */
    public int updateSortOrder(long bookId, long id, int sortOrder) {
        return jdbc.update("UPDATE finance_category SET sort_order=?,version=version+1,updated_at=? WHERE book_id=? AND id=?",
                sortOrder, LocalDateTime.now(ZoneOffset.UTC), bookId, id);
    }

    /** 统计引用该分类（含其二级分类）的交易条数，包含已软删除交易。 */
    public long countReferencedTransactions(long bookId, long categoryId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM finance_transaction t
                WHERE t.book_id=? AND (t.category_id=? OR t.category_id IN
                    (SELECT c.id FROM finance_category c WHERE c.book_id=? AND c.parent_id=?))
                """, Long.class, bookId, categoryId, bookId, categoryId);
        return count == null ? 0 : count;
    }

    /** 统计指定一级分类下的二级分类数量。 */
    public long countChildren(long bookId, long parentId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM finance_category WHERE book_id=? AND parent_id=?",
                Long.class, bookId, parentId);
        return count == null ? 0 : count;
    }

    /** 写入系统预设分类，收入全部为一级，支出含二级。 */
    public void insertDefaults(long bookId) {
        writeDefaults(bookId, CategoryType.EXPENSE);
        writeDefaults(bookId, CategoryType.INCOME);
    }

    /** 按类型写入预设分类，二级分类挂在刚创建的一级分类下。 */
    private void writeDefaults(long bookId, CategoryType type) {
        List<FinanceCategoryDefaults.DefaultCategory> defaults =
                type == CategoryType.EXPENSE ? FinanceCategoryDefaults.EXPENSE : FinanceCategoryDefaults.INCOME;
        for (int index = 0; index < defaults.size(); index++) {
            FinanceCategoryDefaults.DefaultCategory parent = defaults.get(index);
            long parentId = insertSystemCategory(bookId, type.code(), 0L, parent.name(), index);
            for (int childIndex = 0; childIndex < parent.children().size(); childIndex++) {
                insertSystemCategory(bookId, type.code(), parentId, parent.children().get(childIndex), childIndex);
            }
        }
    }

    /** 插入单条系统预设分类。 */
    private long insertSystemCategory(long bookId, int type, long parentId, String name, int sortOrder) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO finance_category(book_id,category_type,parent_id,name,sort_order,is_system,status,version,created_at,updated_at)
                    VALUES(?,?,?,?,?,1,?,0,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, bookId);
            statement.setInt(2, type);
            statement.setLong(3, parentId);
            statement.setString(4, name);
            statement.setInt(5, sortOrder);
            statement.setInt(6, EnableStatus.ENABLED.code());
            statement.setObject(7, now);
            statement.setObject(8, now);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }
}


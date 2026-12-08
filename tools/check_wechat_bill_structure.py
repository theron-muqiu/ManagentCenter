"""Read-only XLSX format inspection; never print personal cell values."""
import sys
import json
from collections import Counter
from zipfile import ZipFile
from openpyxl import load_workbook

path = sys.argv[1]
known_headers = {'交易时间', '交易类型', '交易对方', '商品', '商品说明', '收/支', '金额(元)', '金额（元）', '支付方式', '当前状态', '交易单号', '商户单号', '备注'}
known_labels = {'交易时间', '交易类型', '交易对方', '收/支'}
allow_values = {
    '收/支': {'收入', '支出', '/', '不计收支'},
    '当前状态': {'支付成功', '收款成功', '转账成功', '已转账', '已收钱', '已退款', '退款成功', '已全额退款', '已部分退款', '对方已收钱', '已转账/待收款', '已退还', '转账已退还', '已关闭', '支付失败', '交易关闭', '待收款'},
    '交易类型': {'商户消费', '转账', '微信红包', '群收款', '二维码收款', '二维码付款', '扫二维码付款', '零钱充值', '零钱提现', '信用卡还款', '退款', '转账退款', '红包', '其他'},
}
try:
    with ZipFile(path) as z:
        sizes = [i.file_size for i in z.infolist()]
        if sum(sizes) > 128 * 1024 * 1024:
            print('REJECT: expanded workbook exceeds inspection limit')
            sys.exit(2)
    wb = load_workbook(path, read_only=True, data_only=False, keep_links=False)
    result = {'sheet_count': len(wb.worksheets), 'sheets': []}
    for index, ws in enumerate(wb.worksheets, 1):
        entry = {'sheet_index': index, 'declared_rows': ws.max_row, 'declared_columns': ws.max_column}
        header = None
        column_types = {}
        formats = {}
        enums = {k: Counter() for k in allow_values}
        unknown = Counter()
        records = 0
        formula_count = 0
        id_metrics = {}
        for row_no, row in enumerate(ws.iter_rows(), 1):
            if row_no > 10050:
                entry['inspection_truncated'] = True
                break
            if header is None:
                labels = [str(c.value).strip() if c.value is not None else '' for c in row]
                if known_labels.issubset(set(labels)):
                    header = {i: v for i, v in enumerate(labels) if v in known_headers}
                    entry['header_row'] = row_no
                    entry['recognized_columns'] = [{'column': i + 1, 'name': v} for i, v in header.items()]
                    entry['unknown_header_count'] = sum(bool(v) and v not in known_headers for v in labels)
                continue
            if not any(c.value is not None for c in row):
                continue
            records += 1
            for col, label in header.items():
                if col >= len(row):
                    continue
                c = row[col]
                column_types.setdefault(label, Counter())[c.data_type if c.value is not None else 'empty'] += 1
                # Number formats themselves are not printed: custom formats can contain text.
                formats.setdefault(label, Counter())['text' if c.number_format == '@' else 'general' if c.number_format == 'General' else 'other'] += 1
                if c.data_type == 'f':
                    formula_count += 1
                if label in allow_values:
                    v = str(c.value).strip() if c.value is not None else ''
                    if v in allow_values[label]:
                        enums[label][v] += 1
                    elif v:
                        unknown[label] += 1
                if label in {'交易单号', '商户单号'} and c.value is not None:
                    m = id_metrics.setdefault(label, Counter())
                    m['text_cells' if isinstance(c.value, str) else 'nontext_cells'] += 1
                    s = str(c.value)
                    m['max_length'] = max(m['max_length'], len(s))
        entry['rows_after_header'] = records
        entry['cell_types'] = {k: dict(v) for k, v in column_types.items()}
        entry['number_format_categories'] = {k: dict(v) for k, v in formats.items()}
        entry['recognized_enum_labels'] = {k: sorted(v.keys()) for k, v in enums.items()}
        entry['has_unrecognized_enum_values'] = {k: bool(unknown[k]) for k in allow_values}
        entry['formula_cells_in_known_columns'] = formula_count
        entry['identifier_storage'] = {k: dict(v) for k, v in id_metrics.items()}
        result['sheets'].append(entry)
    wb.close()
    print(json.dumps(result, ensure_ascii=True, indent=2))
except Exception as exc:
    # Do not print exception messages: parsers may include personal cell values.
    print(json.dumps({'inspection_error_type': type(exc).__name__}))
    sys.exit(1)

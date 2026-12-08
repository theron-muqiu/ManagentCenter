"""Inspect CSV schema without logging personal values or raw parser errors."""
import csv
import io
import json
import sys
from collections import Counter
from pathlib import Path

HEADERS = {'交易时间','交易分类','交易对方','对方账号','商品说明','收/支','金额','金额(元)','金额（元）','收/付款方式','支付方式','交易状态','当前状态','交易订单号','交易号','商家订单号','商户订单号','备注'}
ALLOW = {
 '收/支': {'收入','支出','不计收支','不计收支（其他）','其他','/'},
 '交易状态': {'交易成功','交易关闭','退款成功','交易完成','等待付款','等待买家付款','已关闭','支付成功','已退款','退款','交易取消','还款成功','转账成功'},
 '当前状态': {'交易成功','交易关闭','退款成功','交易完成','支付成功','已退款'},
}
try:
    p = Path(sys.argv[1])
    if p.stat().st_size > 20 * 1024 * 1024:
        print('REJECT: file exceeds inspection limit')
        sys.exit(2)
    raw = p.read_bytes()
    text = None
    encoding = None
    for enc in ('utf-8-sig', 'gb18030'):
        try:
            candidate = raw.decode(enc, errors='strict')
        except UnicodeDecodeError:
            continue
        if '交易时间' in candidate and '交易对方' in candidate:
            text, encoding = candidate, enc
            break
    if text is None:
        print('REJECT: no verified encoding and schema match')
        sys.exit(2)
    csv.field_size_limit(65536)
    header = None
    result = {'encoding': encoding, 'utf8_bom': raw.startswith(b'\xef\xbb\xbf')}
    row_count = 0
    widths = Counter()
    labels = {k: set() for k in ALLOW}
    unknown = Counter()
    identifier = {}
    whitespace = Counter()
    amount_shapes = Counter()
    time_shapes = Counter()
    import re
    reader = csv.reader(io.StringIO(text, newline=''), strict=True)
    for logical_no, row in enumerate(reader, 1):
        if logical_no > 10100:
            result['inspection_truncated'] = True
            break
        if header is None:
            cleaned = [v.strip() for v in row]
            if {'交易时间','交易对方','收/支'}.issubset(set(cleaned)):
                header = {i:v for i,v in enumerate(cleaned) if v in HEADERS}
                result['header_logical_row'] = logical_no
                result['header_physical_end_line'] = reader.line_num
                result['recognized_columns'] = [{'column':i+1,'name':v} for i,v in header.items()]
                result['unknown_nonempty_header_count'] = sum(bool(v) and v not in HEADERS for v in cleaned)
                result['header_column_count'] = len(row)
            continue
        if not any(v.strip() for v in row):
            continue
        row_count += 1
        widths[len(row)] += 1
        for i, name in header.items():
            if i >= len(row):
                continue
            v = row[i]
            s = v.strip()
            if v != s:
                whitespace[name] += 1
            if name in ALLOW:
                if s in ALLOW[name]:
                    labels[name].add(s)
                elif s:
                    unknown[name] += 1
            if name in {'交易订单号','交易号','商家订单号','商户订单号'}:
                m = identifier.setdefault(name, {'nonempty':0,'max_trimmed_length':0,'tab_suffix_present':False,'formula_wrapper_present':False})
                if s:
                    m['nonempty'] += 1
                    m['max_trimmed_length'] = max(m['max_trimmed_length'], len(s))
                m['tab_suffix_present'] |= v.endswith('\t')
                m['formula_wrapper_present'] |= s.startswith('="')
            if name in {'金额','金额(元)','金额（元）'}:
                amount_shapes['decimal_text' if re.fullmatch(r'[0-9]+(?:\.[0-9]{1,2})?',s) else 'other'] += 1
            if name == '交易时间':
                time_shapes['yyyy-MM-dd HH:mm:ss' if re.fullmatch(r'\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}',s) else 'other'] += 1
    result['header_found'] = header is not None
    result['nonempty_rows_after_header'] = row_count
    result['row_column_count_distribution'] = dict(widths)
    result['recognized_enum_labels'] = {k:sorted(v) for k,v in labels.items() if v}
    result['has_unrecognized_enum_values'] = {k:bool(v) for k,v in unknown.items()}
    result['fields_with_outer_whitespace'] = sorted(whitespace)
    result['identifier_storage'] = identifier
    result['amount_shapes'] = dict(amount_shapes)
    result['time_shapes'] = dict(time_shapes)
    print(json.dumps(result, ensure_ascii=True, indent=2))
except Exception as exc:
    print(json.dumps({'inspection_error_type':type(exc).__name__}))
    sys.exit(1)

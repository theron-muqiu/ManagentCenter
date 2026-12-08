"""Generate fully synthetic WeChat/Alipay bill fixtures for import tests.

All values are invented: 2030 dates, round amounts, placeholder counterparties.
Never copy or adapt real statement rows into these files.
"""
from datetime import datetime
from pathlib import Path

from openpyxl import Workbook

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "backend" / "src" / "test" / "resources" / "finance" / "import"

WX_HEADERS = ["交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)",
              "支付方式", "当前状态", "交易单号", "商户单号", "备注"]
WX_ROWS = [
    [datetime(2024, 1, 2, 8, 30), "商户消费", "样例商户A", "早餐", "支出", 12.00, "零钱", "支付成功", "SYN-WX-0001", "SYN-M-0001", "合成样例"],
    [datetime(2024, 1, 3, 12, 5), "商户消费", "样例商户B", "午餐", "支出", 28.50, "银行卡(0000)", "支付成功", "SYN-WX-0002", "SYN-M-0002", ""],
    [datetime(2024, 1, 4, 9, 0), "转账", "样例用户C", "转账", "支出", 100.00, "零钱", "对方已收钱", "SYN-WX-0003", "", "合成转账"],
    [datetime(2024, 1, 5, 18, 0), "微信红包", "样例用户D", "红包", "收入", 50.00, "零钱", "已存入零钱", "SYN-WX-0004", "", ""],
    [datetime(2024, 1, 6, 10, 0), "商户消费", "样例商户E", "多行\n备注商品", "支出", 66.00, "零钱", "已全额退款", "SYN-WX-0005", "SYN-M-0005", "合成退款原单"],
    [datetime(2024, 1, 7, 10, 0), "商户消费", "样例商户E", "退款", "收入", 66.00, "零钱", "已退款", "SYN-WX-0006", "SYN-M-0006", "合成退款到账"],
    [datetime(2024, 1, 8, 10, 0), "零钱提现", "样例银行卡", "提现", "/", 200.00, "零钱", "提现已到账", "SYN-WX-0007", "", "服务费0.20"],
]


def build_wechat() -> None:
    wb = Workbook()
    ws = wb.active
    ws.title = "Sheet1"
    ws.append(["微信支付账单明细"])
    ws.append(["微信昵称：[样例用户]"])  # synthetic placeholder, not real identity
    ws.append(["起始时间：[2024-01-01 00:00:00] 终止时间：[2024-01-31 23:59:59]"])
    for _ in range(14):  # header must land on row 18, matching the verified export layout
        ws.append([])
    ws.append(WX_HEADERS)
    for row in WX_ROWS:
        ws.append(row)
    ws.append(["----------------------微信支付账单明细列表--------------------"])
    wb.save(OUT / "wechat-synthetic.xlsx")


def build_alipay() -> None:
    headers = ["交易时间", "交易分类", "交易对方", "对方账号", "商品说明", "收/支",
               "金额", "收/付款方式", "交易状态", "交易订单号", "商家订单号", "备注", ""]
    rows = [
        ["2024-01-02 09:00:00", "餐饮美食", "样例商户A", "sample@example.invalid", "早餐", "支出", "12.00", "余额", "交易成功", "SYN-ALI-0001\t", "SYN-AM-0001\t", "合成样例", ""],
        ["2024-01-03 12:00:00", "日用百货", "样例商户B", "sample@example.invalid", "午餐", "支出", "28.50", "花呗", "交易成功", "SYN-ALI-0002\t", "SYN-AM-0002\t", "", ""],
        ["2024-01-04 15:00:00", "转账", "样例用户C", "sample@example.invalid", "转账", "不计收支", "100.00", "余额", "交易成功", "SYN-ALI-0003\t", "", "", ""],
        ["2024-01-05 16:00:00", "退款", "样例商户A", "sample@example.invalid", "退款", "不计收支", "12.00", "余额", "退款成功", "SYN-ALI-0004\t", "SYN-AM-0001\t", "", ""],
        ["2024-01-06 17:00:00", "日用百货", "样例商户B", "sample@example.invalid", "关闭订单", "支出", "9.90", "余额", "交易关闭", "SYN-ALI-0005\t", "SYN-AM-0005\t", "", ""],
        ["2024-01-07 18:00:00", "其他", "样例用户D", "sample@example.invalid", "收款", "收入", "20.00", "余额", "支付成功", "SYN-ALI-0006\t", "", "", ""],
    ]
    lines = ["支付宝交易明细"] + [f"说明行{i}" for i in range(1, 23)] + [",".join(headers)]
    lines += [",".join(r) for r in rows]
    (OUT / "alipay-synthetic.csv").write_bytes(("\r\n".join(lines) + "\r\n").encode("gb18030"))
    # 第二批使用不同来源编号，便于重复验证“确认后可再次入账另一批”。
    variant = "\r\n".join(lines).replace("SYN-ALI", "SYN-BLI").replace("SYN-AM", "SYN-BM")
    (OUT / "alipay-synthetic-b.csv").write_bytes((variant + "\r\n").encode("gb18030"))


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    build_wechat()
    build_alipay()
    print(f"written: {OUT}")

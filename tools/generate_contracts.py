"""Generate backend/ frontend contract artifacts from tools/contracts/catalog/*.json.

Never hand-edit generated files. Run from repo root:
    python tools/generate_contracts.py            # write
    python tools/generate_contracts.py --check    # fail if outputs differ
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "tools" / "contracts" / "catalog"
ENUMS_JSON = CATALOG / "enums.json"
ERRORS_JSON = CATALOG / "errors.json"
JAVA_ROOT = ROOT / "backend" / "src" / "main" / "java" / "com" / "muqiu" / "managentcenter"
TS_ROOT = ROOT / "frontend" / "src" / "shared"
GENERATED_BANNER = "// 由 tools/generate_contracts.py 依据 tools/contracts/catalog 生成，禁止手改。"


def java_enum(domain: str, item: dict) -> str:
    name = item["name"]
    lines = [f"package com.muqiu.managentcenter.common.enums.{domain};", "",
             f"/** {item['label']}，固定整型编码不可重排。 */",
             f"public enum {name} {{"]
    body = []
    for v in item["values"]:
        body.append(f"    /** {v['label']}。 */ {v['symbol']}({v['code']}, \"{v['label']}\")")
    lines.append(",\n".join(body) + ";")
    lines += ["",
              "    /** 固定持久化与接口编码。 */",
              "    private final int code;",
              "    /** 中文展示名。 */",
              "    private final String label;",
              "",
              f"    {name}(int code, String label) {{",
              "        this.code = code;",
              "        this.label = label;",
              "    }",
              "",
              "    /** 返回固定编码。 */",
              "    public int code() { return code; }",
              "",
              "    /** 返回展示名，不得用于存储或业务判断。 */",
              "    public String label() { return label; }",
              "",
              "    /** 按编码解析，未知编码一律拒绝。 */",
              f"    public static {name} of(int code) {{",
              f"        for ({name} value : values()) if (value.code == code) return value;",
              "        throw new IllegalArgumentException(\"unknown enum code\");",
              "    }",
              "}",
              ""]
    return "\n".join(lines)


def java_error_code(errors: list) -> str:
    lines = ["package com.muqiu.managentcenter.common;", "",
             "/** 公共异常参数库生成的固定错误码，禁止手改；符号见 tools/contracts/catalog/errors.json。 */",
             "public enum ErrorCode {"]
    body = [f"    {e['symbol']}({e['code']}, {e['httpStatus']}, \"{e['template']}\")" for e in errors]
    lines.append(",\n".join(body) + ";")
    lines += ["",
              "    /** 稳定结果码。 */",
              "    private final int code;",
              "    /** HTTP 状态。 */",
              "    private final int httpStatus;",
              "    /** 安全展示模板，不得拼接未受约束的外部原文。 */",
              "    private final String message;",
              "",
              "    ErrorCode(int code, int httpStatus, String message) {",
              "        this.code = code;",
              "        this.httpStatus = httpStatus;",
              "        this.message = message;",
              "    }",
              "",
              "    /** 返回结果码。 */",
              "    public int code() { return code; }",
              "    /** 返回 HTTP 状态。 */",
              "    public int httpStatus() { return httpStatus; }",
              "    /** 返回安全文案。 */",
              "    public String message() { return message; }",
              "}",
              ""]
    return "\n".join(lines)


def upper_snake(name: str) -> str:
    out = []
    for i, ch in enumerate(name):
        if ch.isupper() and i and (name[i - 1].islower() or (i + 1 < len(name) and name[i + 1].islower())):
            out.append("_")
        out.append(ch.upper())
    return "".join(out)


def ts_enums(enums: dict, order: list) -> str:
    lines = [GENERATED_BANNER, ""]
    label_maps = []
    for domain in order:
        for item in enums["domains"][domain]:
            const = upper_snake(item["name"])
            entries = ", ".join(f"{v['symbol']}: {v['code']}" for v in item["values"])
            lines.append(f"/** {item['label']}，与后端 {item['name']} 编码一致。 */")
            lines.append(f"export const {const} = {{ {entries} }} as const")
            lines.append(f"export type {item['name']} = typeof {const}[keyof typeof {const}]")
            pairs = ", ".join(f"[{const}.{v['symbol']}]: '{v['label']}'" for v in item["values"])
            label_maps.append(f"export const {item['name']}Label: Record<number, string> = {{ {pairs} }}")
            lines.append("")
    lines += label_maps
    lines.append("")
    entries = []
    for domain in order:
        for item in enums["domains"][domain]:
            const = upper_snake(item["name"])
            entries.append(f"  {item['name']}: {{ domain: '{domain}', values: {const} }},")
    lines += ["/** 枚举名称到域与编码表的注册表，供契约测试使用。 */",
              "export const ENUMS: Record<string, { domain: string; values: Record<string, number> }> = {",
              *entries, "}", ""]
    return "\n".join(lines)


def ts_errors(errors: list) -> str:
    lines = [GENERATED_BANNER, "",
             "export const SUCCESS_CODE = 0", "",
             "/** 公共异常码到安全提示的映射，禁止在前端拼接后端原文。 */",
             "export const ERROR_MESSAGES: Record<number, string> = {"]
    lines += [f"  {e['code']}: '{e['template']}'," for e in errors]
    lines += ["}", ""]
    return "\n".join(lines)


def build() -> dict:
    enums = json.loads(ENUMS_JSON.read_text(encoding="utf-8"))
    errors_doc = json.loads(ERRORS_JSON.read_text(encoding="utf-8"))
    outputs = {}
    order = ["system", "finance", "imports", "privacy"]
    for domain in order:
        for item in enums["domains"].get(domain, []):
            path = JAVA_ROOT / "common" / "enums" / domain / f"{item['name']}.java"
            outputs[path] = java_enum(domain, item)
    outputs[JAVA_ROOT / "common" / "ErrorCode.java"] = java_error_code(errors_doc["errors"])
    outputs[TS_ROOT / "enums.ts"] = ts_enums(enums, order)
    outputs[TS_ROOT / "errors.ts"] = ts_errors(errors_doc["errors"])
    return outputs


def main() -> int:
    outputs = build()
    check = "--check" in sys.argv
    changed = []
    for path, content in outputs.items():
        current = path.read_text(encoding="utf-8") if path.exists() else None
        if current != content:
            changed.append(path)
            if not check:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content, encoding="utf-8")
    if check and changed:
        print("contract outputs out of date:")
        for p in changed:
            print(f"  {p.relative_to(ROOT)}")
        return 1
    print(("checked" if check else "generated") + f": {len(outputs)} files")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())


"""
从《箱包BOM与物料主数据模板.xlsx》重新生成 backend/src/main/resources/db/04_data_seed.sql 中
“-- >>> BEGIN GENERATED: material_bom” 与 “-- <<< END GENERATED: material_bom” 之间的物料/BOM 段，
文件其余部分（实验二/三排产种子数据）保持不变。

用法（仓库根目录）:
    pip install openpyxl
    python scripts/gen_sql_from_excel.py

规则:
- 字段名严格对齐「MES导入字段对照」Sheet。
- qty_with_loss = ROUND(qty_per * (1 + loss_rate), 3)，按 Decimal 四舍五入（ROUND_HALF_UP），
  与 Excel ROUND 一致，避免浮点误差。
- BOM「装配工序」列在模板中实际填的是部位/说明文字（如“侧袋”“主袋”“1箱装20个”），
  不属于 裁料/车缝/总装/包装 枚举，因此落库到 remark，operation 置 NULL（见 .context/ADR.md ADR-005）。
- 幂等：INSERT ... SELECT ... WHERE NOT EXISTS（物料按 material_code，BOM 按 parent_code+component_code，
  根节点 parent_code 为 NULL 时用 IS NULL 判断），可重复执行，风格与实验三 data.sql 一致。
- 校验：物料 67 条、BOM 41 条，BOM 子件/父件编码均存在于物料主数据，类别码与编码前缀一致。
"""
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path
import sys

import openpyxl

ROOT = Path(__file__).resolve().parent.parent
XLSX = ROOT / "箱包BOM与物料主数据模板.xlsx"
OUT = ROOT / "backend" / "src" / "main" / "resources" / "db" / "04_data_seed.sql"
BEGIN = "-- >>> BEGIN GENERATED: material_bom"
END = "-- <<< END GENERATED: material_bom"

OPERATIONS = {"裁料", "车缝", "总装", "包装"}


def q(v):
    if v is None or (isinstance(v, str) and v.strip() == ""):
        return "NULL"
    return "'" + str(v).strip().replace("'", "''") + "'"


def dec(v, places):
    d = Decimal(str(v)).quantize(Decimal(1).scaleb(-places), rounding=ROUND_HALF_UP)
    return format(d, "f")


def main():
    wb = openpyxl.load_workbook(XLSX, data_only=False)
    assert len(wb.sheetnames) == 5, wb.sheetnames

    # ---------- 物料主数据 ----------
    ws = wb["物料主数据"]
    rows = [r for r in ws.iter_rows(min_row=2, values_only=True) if r[0]]
    materials = []
    codes = set()
    for r in rows:
        code, group, group_name, name, spec, uom, proc, loss, remark = r[:9]
        prefix = code.split("-")[0]
        if prefix != group:
            sys.exit(f"类别码与编码前缀不一致: {code} / {group}")
        if code in codes:
            sys.exit(f"物料编码重复: {code}")
        codes.add(code)
        materials.append((code, group, group_name, name, spec, uom, proc, loss, remark))
    assert len(materials) == 67, len(materials)

    # ---------- BOM清单 ----------
    ws = wb["BOM清单"]
    boms = []
    for r in ws.iter_rows(min_row=2, values_only=True):
        if r[3] is None:
            continue
        level, parent, _pname, comp, _cname, _spec, _uom, qty, loss, _formula, op_col, remark = r[:12]
        if comp not in codes:
            sys.exit(f"BOM 子件不存在于物料主数据: {comp}")
        if parent is not None and parent not in codes:
            sys.exit(f"BOM 父件不存在于物料主数据: {parent}")
        loss = loss or 0
        qwl = (Decimal(str(qty)) * (1 + Decimal(str(loss)))).quantize(Decimal("0.001"), rounding=ROUND_HALF_UP)
        if op_col in OPERATIONS:
            operation, note = op_col, remark
        else:
            operation = None
            note = "；".join(x for x in (op_col, remark) if x)
        boms.append((int(level), parent, comp, qty, loss, qwl, operation, note or None))
    assert len(boms) == 41, len(boms)

    lines = [
        BEGIN,
        f"-- 来源：箱包BOM与物料主数据模板.xlsx；物料主数据 {len(materials)} 条，BOM 清单 {len(boms)} 条",
        "-- qty_with_loss = ROUND(qty_per * (1 + loss_rate), 3)",
        "-- ---------- mes_material ----------",
    ]
    for m in materials:
        code, group, group_name, name, spec, uom, proc, loss, remark = m
        lines.append(
            "INSERT INTO mes_material (material_code, material_group, group_name, material_name, specification, "
            "base_uom, procurement_type, loss_rate, remark) "
            f"SELECT {q(code)}, {q(group)}, {q(group_name)}, {q(name)}, {q(spec)}, {q(uom)}, {q(proc)}, {dec(loss, 4)}, {q(remark)} "
            f"WHERE NOT EXISTS (SELECT 1 FROM mes_material WHERE material_code = {q(code)});"
        )
    lines.append("-- ---------- mes_bom ----------")
    for b in boms:
        level, parent, comp, qty, loss, qwl, op, note = b
        parent_cond = "parent_code IS NULL" if parent is None else f"parent_code = {q(parent)}"
        lines.append(
            "INSERT INTO mes_bom (bom_level, parent_code, component_code, qty_per, loss_rate, qty_with_loss, operation, remark) "
            f"SELECT {level}, {q(parent)}, {q(comp)}, {dec(qty, 4)}, {dec(loss, 4)}, {dec(qwl, 3)}, {q(op)}, {q(note)} "
            f"WHERE NOT EXISTS (SELECT 1 FROM mes_bom WHERE {parent_cond} AND component_code = {q(comp)});"
        )
    lines.append(END)
    text = OUT.read_text(encoding="utf-8")
    if text.count(BEGIN) != 1 or text.count(END) != 1:
        sys.exit(f"{OUT} 中生成标记缺失或重复")
    head, rest = text.split(BEGIN, 1)
    _, tail = rest.split(END, 1)
    OUT.write_text(head + "\n".join(lines) + tail, encoding="utf-8", newline="\n")
    print(f"OK: {OUT} materials={len(materials)} boms={len(boms)}")


if __name__ == "__main__":
    main()

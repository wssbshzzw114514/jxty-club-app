# -*- coding: utf-8 -*-
"""从学校真实花名册 Excel 生成服务端种子 SQL（seed-roster.sql）。

用法：
    python tools/gen_roster_seed.py [--src "校园花名册（开发参照）"] [--out backend/db/seed-roster.sql]
        [--backfill-out backend/db/migration-v15.sql]

数据来源与清洗规则见 README「花名册数据来源」：
  1. 23 级、24 级：`学校总人数 23-25届.xlsx` 的 Sheet1，按「一列一个班」的版式分块读取，
     块起始行为表头（含“序号”），向下读到“现班级人数 / 备注 / 空行”为止。
  2. 25 级：`25级人数统计  1132人.xlsx` 的 sheet0，按「一行一个学生」读取（序号/姓名/性别/班级）。
  3. 24 级的身份证与性别：同文件 Sheet2 的前 12 列，按（班级, 姓名）匹配补齐。
  4. 没有身份证的学生写占位标记 pending（后台显示“未录入”，可后续补录）。
  5. 手机号真实名单里没有，统一留空（NULL），后台可逐个补录。
  6. v2.1.1：有身份证的学生同时写 id_card_mask（前 3 后 4 脱敏串），供学生详情显示。

输出为幂等的 INSERT ... SELECT ... WHERE NOT EXISTS 语句，可反复执行；
--backfill-out 另生成已有库回填脱敏串的迁移脚本。
"""
from __future__ import annotations

import argparse
import hashlib
import io
import re
import sys
from pathlib import Path

try:
    import openpyxl
except ImportError:  # pragma: no cover
    sys.exit("需要 openpyxl：pip install openpyxl")

CREATE_TIME = "2025-09-01 08:00:00"
GRADE_RE = re.compile(r"^(\d{2})\D")


def grade_of(class_name: str) -> str:
    """班级名 → 年级。与后端 SchoolClassService.guessGrade 保持一致：前两位数字 + 级。

    如 `24工业机器人2班` → `24级`。识别不了就抛错，避免静默写错年级。
    """
    match = GRADE_RE.match((class_name or "").strip())
    if not match:
        raise ValueError(f"无法从班级名推断年级：{class_name!r}")
    return match.group(1) + "级"

NAME_NOISE = re.compile(r"(\s+|征兵.*$|保留学籍.*$|退学.*$|转学.*$)")


def clean_name(value) -> str:
    if value is None:
        return ""
    text = str(value).strip().replace("\u3000", "").replace(" ", "")
    text = NAME_NOISE.sub("", text)
    return text


def read_class_blocks(path: Path):
    """读取「一列一个班」的版式，返回 [(class_name, [names])]。"""
    wb = openpyxl.load_workbook(path, data_only=True)
    ws = wb[wb.sheetnames[0]]
    blocks = []
    current = None
    for row in ws.iter_rows(values_only=True):
        cells = list(row) + [None] * 30
        first = cells[0]
        first_text = str(first).strip() if first is not None else ""
        # 表头行：第一列是“序号”，其后若干列是班级名
        if first_text == "序号":
            if current:
                blocks.append(current)
            classes = []
            for value in cells[1:]:
                name = str(value).strip() if value is not None else ""
                classes.append(name if name else None)
            # 25 级是「一行一个学生」的版式，表头是 序号/姓名/性别/班级，
            # 这种块按列读会把性别、班级当成班级名，直接跳过（25 级走 read_25_rows）
            if any(c in ("姓名", "性别", "班级", "身份证号") for c in classes[:4] if c):
                current = None
                continue
            current = {"classes": classes, "names": [[] for _ in classes]}
            continue
        if current is None:
            continue
        # 结束标志
        if first_text in ("现班级人数", "备注") or first_text.startswith("技工院校") or "花名册" in first_text:
            blocks.append(current)
            current = None
            continue
        if not first_text:
            # 整行空：一个班级都没数据时视为块结束
            if all(c is None or not str(c).strip() for c in cells[1:]):
                blocks.append(current)
                current = None
            continue
        for index, class_name in enumerate(current["classes"]):
            if not class_name:
                continue
            cell = cells[index + 1]
            name = clean_name(cell)
            if name:
                current["names"][index].append(name)
    if current:
        blocks.append(current)

    result = []
    for block in blocks:
        for index, class_name in enumerate(block["classes"]):
            if class_name and block["names"][index]:
                result.append((class_name, block["names"][index]))
    return result


def read_25_rows(path: Path):
    """25 级：一行一个学生，返回 [(class, name, gender)]。"""
    wb = openpyxl.load_workbook(path, data_only=True)
    ws = wb["sheet0"]
    rows = []
    for row in ws.iter_rows(min_row=1, values_only=True):
        cells = list(row) + [None] * 4
        name = clean_name(cells[1])
        class_name = str(cells[3]).strip() if cells[3] else ""
        if not name or not class_name or name in ("姓名",):
            continue
        gender = str(cells[2]).strip() if cells[2] else ""
        rows.append((class_name, name, gender))
    return rows


def read_24_details(path: Path):
    """24 级明细：返回 {(class, name): (id_card, gender)}。"""
    wb = openpyxl.load_workbook(path, data_only=True)
    if "Sheet2" not in wb.sheetnames:
        return {}
    ws = wb["Sheet2"]
    details = {}
    for row in ws.iter_rows(values_only=True):
        cells = list(row) + [None] * 14
        name = clean_name(cells[0])
        if not name:
            continue
        gender = str(cells[1]).strip() if cells[1] else ""
        class_name = str(cells[3]).strip() if cells[3] else ""
        id_card = str(cells[9]).strip() if cells[9] else ""
        if not class_name or not re.fullmatch(r"\d{17}[\dXx]", id_card):
            continue
        details.setdefault((class_name, name), (id_card.upper(), gender))
    return details


def sha256(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def mask_id_card(text: str) -> str:
    """身份证脱敏串（前 3 后 4），与后端 RosterUtils.maskIdCard 一致。"""
    if not text or len(text) < 7:
        return ""
    return text[:3] + "*" * (len(text) - 7) + text[-4:]


def sql_escape(text: str) -> str:
    return text.replace("\\", "\\\\").replace("'", "''")


def build_rows(src: Path):
    total_blocks = read_class_blocks(src / "学校总人数 23-25届.xlsx")
    rows_25 = read_25_rows(src / "25级人数统计  1132人.xlsx")
    details = read_24_details(src / "25级人数统计  1132人.xlsx")

    rows = []
    for class_name, names in total_blocks:
        for name in names:
            rows.append((class_name, name, None, None))
    for class_name, name, gender in rows_25:
        rows.append((class_name, name, None, gender))

    merged = {}
    for class_name, name, _, gender in rows:
        key = (class_name, name)
        if key in merged:
            continue
        id_card, detail_gender = details.get(key, (None, None))
        merged[key] = {
            "class": class_name,
            "name": name,
            "gender": detail_gender or gender or None,
            "id_card": id_card,
        }
    return merged


def write_sql(rows: dict, out: Path):
    grades = sorted({grade_of(row["class"]) for row in rows.values()})
    lines = [
        "-- 学生花名册真实数据（江西铜产业高级技工学校 23/24/25 级）",
        "-- ---------------------------------------------------------------------------",
        "-- 由 tools/gen_roster_seed.py 从「校园花名册（开发参照）」生成，请勿手工修改。",
        "-- 学期列（semester）存年级，取班级名前两位（24工业机器人2班 → 24级）；",
        "-- 身份证只存 SHA-256 哈希，缺失记 pending（后台显示“未录入”）；",
        "-- id_card_mask 只存前 3 后 4 脱敏串，供学生详情显示当前身份证，不存明文；",
        "-- 手机号真实名单没有，统一留空，由管理员在「学生花名册」里补录。",
        "-- 全部语句幂等：按（年级, 班级, 姓名）判重，可反复执行。",
        "-- ---------------------------------------------------------------------------",
        f"-- 学生总数：{len(rows)}",
        f"-- 年级：{'、'.join(grades)}",
        "",
    ]
    classes = sorted({row["class"] for row in rows.values()})
    lines.append(f"-- 班级数：{len(classes)}")
    lines.append("")
    for key in sorted(rows):
        row = rows[key]
        grade = grade_of(row["class"])
        class_name = sql_escape(row["class"])
        name = sql_escape(row["name"])
        gender = "NULL" if not row["gender"] else "'" + sql_escape(row["gender"]) + "'"
        id_card = row["id_card"]
        hash_value = "pending" if not id_card else sha256(id_card)
        mask_value = mask_id_card(id_card)
        mask_sql = "NULL" if not mask_value else "'" + sql_escape(mask_value) + "'"
        lines.append(
            "INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `gender`, "
            "`id_card_hash`, `id_card_mask`, `phone`, `status`, `create_time`, `update_time`)\n"
            f"SELECT '{grade}', '{class_name}', '{name}', {gender}, '{hash_value}', {mask_sql}, "
            f"NULL, 1, '{CREATE_TIME}', '{CREATE_TIME}'\n"
            "WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = "
            f"'{grade}' AND `class_name` = '{class_name}' AND `real_name` = '{name}');"
        )
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return len(rows), len(classes)


def write_backfill(rows: dict, out: Path) -> int:
    """生成已有库回填 id_card_mask 的幂等迁移脚本（只补空值，不覆盖新录入的脱敏串）。"""
    lines = [
        "-- ============================================================",
        "-- v2.1.1：学生详情显示当前身份证（脱敏，前 3 后 4）",
        "--",
        "-- 身份证号仍只存 SHA-256 哈希；id_card_mask 仅保存脱敏串（如 360***********1234），",
        "-- 供管理员在学生详情查看当前证件号，不涉及明文存储。",
        "-- 幂等：ADD COLUMN 重复执行由 spring.sql.init continue-on-error 忽略；",
        "-- UPDATE 只补 id_card_mask 为空的老数据，不覆盖导入/补录/编辑时写入的新值。",
        "-- ============================================================",
        "",
        "ALTER TABLE `student_roster` ADD COLUMN `id_card_mask` varchar(32) DEFAULT NULL;",
        "",
    ]
    count = 0
    for key in sorted(rows):
        row = rows[key]
        mask_value = mask_id_card(row["id_card"])
        if not mask_value:
            continue
        grade = grade_of(row["class"])
        class_name = sql_escape(row["class"])
        name = sql_escape(row["name"])
        lines.append(
            f"UPDATE `student_roster` SET `id_card_mask` = '{sql_escape(mask_value)}'\n"
            f"WHERE `semester` = '{grade}' AND `class_name` = '{class_name}' "
            f"AND `real_name` = '{name}' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');"
        )
        count += 1
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return count


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--src", default="校园花名册（开发参照）")
    parser.add_argument("--out", default="backend/db/seed-roster.sql")
    parser.add_argument("--backfill-out", default=None)
    args = parser.parse_args()

    root = Path(__file__).resolve().parent.parent
    src = (root / args.src) if not Path(args.src).is_absolute() else Path(args.src)
    if not src.exists():
        # 生成脚本放在源码仓库时，数据目录在交付工作区
        src = Path("E:/WorkBuddy_Workspace/社团管理软件 江西铜产业高级技工学校") / args.src
    out = (root / args.out) if not Path(args.out).is_absolute() else Path(args.out)

    rows = build_rows(src)
    total, classes = write_sql(rows, out)
    print(f"已生成 {out}：{total} 名学生，{classes} 个班级")
    if args.backfill_out:
        backfill = (root / args.backfill_out) if not Path(args.backfill_out).is_absolute() else Path(args.backfill_out)
        print(f"已生成 {backfill}：{write_backfill(rows, backfill)} 条回填")


if __name__ == "__main__":
    main()

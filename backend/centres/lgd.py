"""Read and validate the three LGD workbook exports without database writes."""

import re
from pathlib import Path

from openpyxl import load_workbook


class LGDDataError(ValueError):
    """An input workbook cannot be safely imported."""


def _key(value):
    return re.sub(r"[^a-z0-9]", "", str(value or "").lower())


def _number(value, context):
    if isinstance(value, bool) or value is None:
        raise LGDDataError(f"{context}: expected a positive integer")
    text = str(value).strip()
    if re.fullmatch(r"[0-9]+(?:\.0+)?", text) is None:
        raise LGDDataError(f"{context}: expected a positive integer")
    number = int(text.split(".")[0])
    if number <= 0 or number > 2147483647 or len(str(number)) > 16:
        raise LGDDataError(f"{context}: integer out of range")
    return number


def _text(value, context, required=True):
    text = str(value).strip() if value is not None else ""
    if (required and not text) or len(text) > 255:
        raise LGDDataError(f"{context}: missing or longer than 255 characters")
    return text


def _rows(path, expected):
    path = Path(path)
    if not path.is_file() or path.suffix.lower() != ".xlsx":
        raise LGDDataError(f"{path}: expected an existing .xlsx file")
    try:
        workbook = load_workbook(path, read_only=True, data_only=False)
        try:
            sheet = workbook.worksheets[0]
            header = next(sheet.iter_rows(min_row=2, max_row=2, values_only=True))
            normalized = [_key(value) for value in header]
            indexes = {}
            for field, title in expected.items():
                needle = _key(title)
                if normalized.count(needle) != 1:
                    raise LGDDataError(f"{path.name}: missing or duplicate header {title!r} in row 2")
                indexes[field] = normalized.index(needle)
            result = []
            for row_number, row in enumerate(sheet.iter_rows(min_row=3, values_only=True), 3):
                if not any(value is not None and str(value).strip() for value in row):
                    continue
                result.append((row_number, {field: row[index] if index < len(row) else None for field, index in indexes.items()}))
            if not result:
                raise LGDDataError(f"{path.name}: no data rows")
            return result
        finally:
            workbook.close()
    except LGDDataError:
        raise
    except Exception as exc:
        raise LGDDataError(f"Cannot read {path.name}: {exc}") from exc


def read_lgd(states_path, districts_path, blocks_path):
    state_rows = _rows(states_path, {"code": "State Code", "name": "State Name (In English)", "local_name": "State Name (In Local)", "version": "State Version", "kind": "State or UT"})
    district_rows = _rows(districts_path, {"code": "District Code", "name": "District Name (In English)", "state": "State Code"})
    block_rows = _rows(blocks_path, {"code": "Development Block Code", "name": "Development Block Name (In English)", "local_name": "Development Block Name (In Local)", "version": "Development Block Version", "district": "District Code", "state": "State Code"})
    states, districts, blocks, links = {}, {}, {}, set()
    for row, values in state_rows:
        context = f"states row {row}"
        code = str(_number(values["code"], context))
        kind = _text(values["kind"], context).upper()
        if kind not in {"S", "U"} or code in states:
            raise LGDDataError(f"{context}: invalid kind or duplicate state code {code}")
        states[code] = {"name": _text(values["name"], context), "local_name": _text(values["local_name"], context, False), "kind": kind, "source_version": _number(values["version"], context)}
    for row, values in district_rows:
        context = f"districts row {row}"
        code, state = str(_number(values["code"], context)), str(_number(values["state"], context))
        if code in districts or state not in states:
            raise LGDDataError(f"{context}: duplicate district {code} or missing parent state {state}")
        districts[code] = {"name": _text(values["name"], context), "state_id": state}
    for row, values in block_rows:
        context = f"blocks row {row}"
        code = str(_number(values["code"], context))
        district, state = str(_number(values["district"], context)), str(_number(values["state"], context))
        if district not in districts:
            raise LGDDataError(f"{context}: district {district} is missing")
        if districts[district]["state_id"] != state:
            raise LGDDataError(f"{context}: state {state} does not match district {district}")
        fields = {"name": _text(values["name"], context), "local_name": _text(values["local_name"], context, False), "source_version": _number(values["version"], context)}
        if code in blocks and blocks[code] != fields:
            raise LGDDataError(f"{context}: conflicting name, local name or version for block {code}")
        if (code, district) in links:
            raise LGDDataError(f"{context}: duplicate block/district pair {code}/{district}")
        blocks[code] = fields
        links.add((code, district))
    block_states = {}
    for block, district in links:
        block_states.setdefault(block, set()).add(districts[district]["state_id"])
    cross_state = {code: sorted(state_ids) for code, state_ids in block_states.items() if len(state_ids) > 1}
    return states, districts, blocks, links, cross_state

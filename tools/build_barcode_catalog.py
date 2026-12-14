"""Build the bundled Taiwan catalogue from Open Food Facts' public Parquet snapshot."""
import argparse
import datetime
import json
import re
import sqlite3
from pathlib import Path

import duckdb

SOURCE = "https://huggingface.co/datasets/openfoodfacts/product-database/resolve/main/food.parquet"

def normal_code(value):
    if not value or not re.fullmatch(r"(?:[0-9]{8}|[0-9]{12,14})", value):
        return ""
    digits = [int(n) for n in value]
    checksum = sum((3 if i % 2 == 0 else 1) * n for i, n in enumerate(reversed(digits[:-1])))
    return value.lstrip("0") if (10 - checksum % 10) % 10 == digits[-1] else ""

def choose_name(product_names, generic_names):
    def score(entry):
        lang = (entry.get("lang") or "").lower().replace("_", "-")
        return {"zh-tw": 0, "zh-hant": 0, "zh": 1, "zh-hk": 1, "main": 2, "en": 3}.get(lang, 4)

    for entries in (product_names, generic_names):
        candidates = [item for item in entries or [] if item and item.get("text") and item["text"].strip()]
        if candidates:
            text = min(candidates, key=score)["text"]
            return " ".join(text.split())[:80]
    return ""

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", default=SOURCE)
    parser.add_argument("--output", default="app/src/main/assets/catalog/off-taiwan.db")
    parser.add_argument("--resolved-url-file", type=Path, help="Temporary signed CDN URL to avoid repeated resolver requests")
    args = parser.parse_args()
    source = args.resolved_url_file.read_text().strip() if args.resolved_url_file else args.source
    db = duckdb.connect()
    if source.startswith("https://"):
        db.execute("INSTALL httpfs; LOAD httpfs; SET allow_asterisks_in_http_paths = true; SET threads = 8")
    print("Reading the projected Open Food Facts columns", flush=True)
    rows = db.execute("""
        SELECT code, product_name, generic_name
        FROM read_parquet(?)
        WHERE list_contains(countries_tags, 'en:taiwan') OR starts_with(ltrim(code, '0'), '471')
        ORDER BY last_modified_t DESC NULLS LAST
    """, [source])
    print("Building the Taiwan index", flush=True)
    products = {}
    for code, names, generic in rows.fetchall():
        key = normal_code(code)
        if key and key not in products:
            label = choose_name(names, generic)
            if label:
                products[key] = label
    if not products:
        raise RuntimeError("No usable Taiwan products found")
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    temp = output.with_suffix(".new")
    temp.unlink(missing_ok=True)
    with sqlite3.connect(temp) as conn:
        conn.execute("CREATE TABLE products (code TEXT PRIMARY KEY, name TEXT NOT NULL) WITHOUT ROWID")
        conn.executemany("INSERT INTO products VALUES (?, ?)", sorted(products.items()))
        conn.execute("PRAGMA user_version=1")
    conn.close()
    temp.replace(output)
    metadata = {
        "source": args.source, "license": "ODbL-1.0 and DbCL-1.0",
        "built_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "selection": "Taiwan country tag or 471 barcode prefix; valid GTIN and product name",
        "products": len(products)
    }
    output.with_suffix(".json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(metadata))

if __name__ == "__main__":
    main()




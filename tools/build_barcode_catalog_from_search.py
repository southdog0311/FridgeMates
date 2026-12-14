import json, pathlib, sqlite3, time, sys, urllib.request, urllib.parse
from datetime import datetime, timezone
from urllib.error import HTTPError, URLError
from build_barcode_catalog import normal_code
cached_only = '--cached-only' in sys.argv
folder = pathlib.Path('tmp/off-tw-pages')
folder.mkdir(parents=True, exist_ok=True)
origin = 'https://tw.openfoodfacts.org/cgi/search.pl'
rows = {}
page = 1
count = 0
while True:
    cache = folder / (str(page) + '.json')
    if cache.exists():
        data = json.loads(cache.read_text(encoding='utf-8'))
    elif cached_only:
        break
    else:
        query = urllib.parse.urlencode(dict(search_simple=1, action='process', json=1,
            page_size=100, fields='code,product_name,product_name_zh,product_name_en,generic_name,sort_key',
            sort_by='unique_scans_n', page=page))
        for tries in range(4):
            try:
                req = urllib.request.Request(origin + '?' + query,
                    headers={'User-Agent':'FridgeMates/3.0.3 (Android)', 'Accept':'application/json'})
                with urllib.request.urlopen(req, timeout=25) as response:
                    data = json.load(response)
                if 'products' not in data:
                    raise ValueError('Invalid search response')
                cache.write_text(json.dumps(data, ensure_ascii=False), encoding='utf-8')
                break
            except (URLError, ValueError, TimeoutError) as error:
                print(f'Page {page}: retry {tries + 1} ({type(error).__name__})', flush=True)
                if tries == 3:
                    raise
                time.sleep(65 if isinstance(error, HTTPError) and error.code == 429 else 8)
        time.sleep(7)
    count = data['count']
    for item in data['products']:
        code = normal_code(item.get('code'))
        name = next((n.strip() for k in ['product_name_zh','product_name','product_name_en','generic_name']
                     if isinstance(n := item.get(k),str) and n.strip()), '')
        if code and name:
            rows.setdefault(code, ' '.join(name.split())[:80])
    print(f'Page {page} of {(count+99)//100}: {len(rows)} valid products', flush=True)
    if page * 100 >= count or not data['products']:
        break
    page += 1

output = pathlib.Path('app/src/main/assets/catalog/off-taiwan.db')
temp = output.with_suffix('.new')
temp.unlink(missing_ok=True)
with sqlite3.connect(temp) as conn:
    conn.execute('CREATE TABLE products (code TEXT PRIMARY KEY, name TEXT NOT NULL) WITHOUT ROWID')
    conn.executemany('INSERT INTO products VALUES (?,?)', sorted(rows.items()))
    conn.execute('PRAGMA user_version=1')
conn.close()
temp.replace(output)
metadata = {'source': origin, 'license':'ODbL-1.0 and DbCL-1.0', 'selection':
    'Taiwan store search, available records with valid GTIN and non-empty product name',
    'total_reported':count, 'pages_loaded': page - (1 if cached_only else 0), 'products':len(rows), 'built_at':datetime.now(timezone.utc).isoformat()}
output.with_suffix('.json').write_text(json.dumps(metadata, indent=2)+'\n', encoding='utf-8')
print(json.dumps(metadata), flush=True)




#!/usr/bin/env python3
"""Fetch one Wikimedia Commons image per catalogue product and attach via admin API.

Usage (dev backend on :8082):
  1. PUT a staff token in /tmp/f2c-dev-token.txt  (or edit TOKEN below)
  2. python3 scripts/fetch-product-images.py

Resumable: progress is checkpointed to /tmp/f2c-image-state.json.
Images are public-domain/CC-licensed Commons files matched by product name —
review mismatches before production use.
"""
import csv, json, os, ssl, time, urllib.request, urllib.parse

BASE = os.environ.get('F2C_API', 'http://localhost:8082/api/v1')
ROOT = os.environ.get('F2C_DATASET', 'Farmers2Customers_Original_Catalogue')
TOKEN = os.environ.get('F2C_TOKEN') or open('/tmp/f2c-dev-token.txt').read().strip()
STATE = '/tmp/f2c-image-state.json'
CERTS = '/Library/Frameworks/Python.framework/Versions/3.14/lib/python3.14/site-packages/certifi/cacert.pem'
SSL_CTX = ssl.create_default_context(cafile=CERTS if os.path.exists(CERTS) else None)

def api(path, method='GET', data=None, headers=None):
    req = urllib.request.Request(BASE + path, data=data, method=method,
        headers={'Authorization': f'Bearer {TOKEN}', **(headers or {})})
    return json.load(urllib.request.urlopen(req, timeout=30))

def get_json(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'F2C-catalogue-loader/1.0'})
    return urllib.request.urlopen(req, timeout=30, context=SSL_CTX)

ids = {}
page = 0
while True:
    d = api(f'/admin/products?size=100&page={page}')
    content = d.get('content', d if isinstance(d, list) else [])
    for p in content:
        ids[p.get('sku')] = p.get('id')
    if len(content) < 100:
        break
    page += 1
print('products indexed:', len(ids), flush=True)

rows = [r for r in csv.DictReader(open(f'{ROOT}/data/products.csv', encoding='utf-8-sig'))]
already = {r['sku'] for r in rows
           if r['image_local_path'] and os.path.exists(os.path.join(ROOT, r['image_local_path']))}
state = json.load(open(STATE)) if os.path.exists(STATE) else {}
for s in already:
    state.setdefault(s, 'ok')

def commons_image_url(query):
    q = urllib.parse.urlencode({
        'action': 'query', 'format': 'json', 'origin': '*',
        'generator': 'search', 'gsrsearch': f'filetype:bitmap {query}',
        'gsrnamespace': '6', 'gsrlimit': '8',
        'prop': 'imageinfo', 'iiprop': 'url|mime', 'iiurlwidth': '400',
    })
    data = json.load(get_json('https://commons.wikimedia.org/w/api.php?' + q))
    pages = (data.get('query') or {}).get('pages') or {}
    cands = []
    for pg in pages.values():
        ii = (pg.get('imageinfo') or [{}])[0]
        if ii.get('mime') in ('image/jpeg', 'image/png') and ii.get('thumburl'):
            title = pg.get('title', '').lower()
            score = (2 if query.lower() in title else 0) + \
                    (1 if any(w in title for w in ('fruit', 'vegetable', 'food')) else 0)
            cands.append((score, ii['thumburl']))
    return max(cands)[1] if cands else None

def upload(pid, name, img_bytes, ctype):
    boundary = '----f2cb'
    body = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
            f'Content-Type: {ctype}\r\n\r\n').encode() + img_bytes + \
           f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="altText"\r\n\r\nproduct\r\n--{boundary}--\r\n'.encode()
    req = urllib.request.Request(f'{BASE}/admin/products/{pid}/images', data=body, method='POST',
        headers={'Authorization': f'Bearer {TOKEN}', 'Content-Type': f'multipart/form-data; boundary={boundary}'})
    return json.load(urllib.request.urlopen(req, timeout=60))

done = skipped = failed = 0
for i, r in enumerate(rows):
    sku = r['sku']
    pid = ids.get(sku)
    if not pid:
        failed += 1; continue
    if state.get(sku) == 'ok':
        skipped += 1; continue
    try:
        url = commons_image_url(r['name_en'])
        if not url:
            state[sku] = 'noimage'; failed += 1
        else:
            img = get_json(url).read()
            ctype = 'image/png' if url.lower().split('?')[0].endswith('.png') else 'image/jpeg'
            upload(pid, 'product.' + ('png' if ctype.endswith('png') else 'jpg'), img, ctype)
            state[sku] = 'ok'; done += 1
    except Exception as e:
        state[sku] = f'err:{type(e).__name__}'
        failed += 1
    if (i + 1) % 25 == 0:
        json.dump(state, open(STATE, 'w'))
        print(f'{i+1}/{len(rows)} done={done} skip={skipped} fail={failed}', flush=True)
    time.sleep(0.15)

json.dump(state, open(STATE, 'w'))
print(f'FINISHED done={done} skipped={skipped} failed={failed}', flush=True)

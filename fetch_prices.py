# 인생노트 시세 수집기 (GitHub Actions / 수동 실행 공용)
# python3 fetch_prices.py <site_dir> <bootstrap|midnight|noon>
#  site_dir/data/stocks.json 의 종목 전부를 Yahoo spark API(20개씩)로 받아
#  data/latest.json(현재가), data/daily.json(최근 62일 일별), data/monthly.json(월말) 을 만든다.
import json, sys, os, time, urllib.request, urllib.parse, datetime as dt
KST = dt.timezone(dt.timedelta(hours=9))
site, mode = sys.argv[1], sys.argv[2]
D = os.path.join(site, 'data')
def rd(n, default):
    try: return json.load(open(os.path.join(D, n)))
    except Exception: return default
def wr(n, obj):
    json.dump(obj, open(os.path.join(D, n), 'w'), ensure_ascii=False, separators=(',', ':'))
stocks = rd('stocks.json', [])
ysym = {'USDKRW': 'KRW=X'}
for code, name, mkt, typ, alias in stocks:
    ysym[code] = code if mkt == 'US' else f'{code}.{mkt}'
back = {v: k for k, v in ysym.items()}
def spark(syms, rng, itv):
    out = {}
    for i in range(0, len(syms), 20):
        q = urllib.parse.quote(','.join(syms[i:i + 20]), safe=',')
        for attempt in range(3):
            try:
                host = ('query1', 'query2')[attempt % 2]
                r = urllib.request.Request(f'https://{host}.finance.yahoo.com/v7/finance/spark?symbols={q}&range={rng}&interval={itv}', headers={'User-Agent': 'Mozilla/5.0'})
                for x in json.load(urllib.request.urlopen(r, timeout=30))['spark']['result']:
                    resp = (x.get('response') or [None])[0]
                    if resp: out[x['symbol']] = resp
                break
            except Exception as e:
                time.sleep(2 + attempt * 3)
        time.sleep(0.15)
    return out
def closes(resp):
    off = resp['meta'].get('gmtoffset', 0); m = {}
    q = (resp.get('indicators', {}).get('quote') or [{}])[0].get('close') or []
    for t, c in zip(resp.get('timestamp') or [], q):
        if c is not None: m[dt.datetime.fromtimestamp(t + off, dt.timezone.utc).date().isoformat()] = round(c, 4)
    return m
now = dt.datetime.now(KST)
target = (now - dt.timedelta(hours=2)).date().isoformat()   # 밤 12시 실행이면 방금 끝난 날짜
allsyms = list(back.keys())
res = spark(allsyms, '3mo' if mode == 'bootstrap' else '5d', '1d')
# latest
latest = {'t': now.isoformat(timespec='minutes'), 'p': {}}
for ys, r in res.items():
    m = r['meta']; p = m.get('regularMarketPrice')
    if p is None: continue
    latest['p'][back[ys]] = [round(p, 4), round(m.get('chartPreviousClose') or p, 4) if mode != 'bootstrap' else round(p, 4)]
# 정확한 '전일 종가'는 5d 종가의 마지막 이전 값
for ys, r in res.items():
    c = closes(r); ks = sorted(c)
    if back[ys] in latest['p'] and len(ks) >= 2:
        today_local = dt.datetime.fromtimestamp(r['meta'].get('regularMarketTime', 0) + r['meta'].get('gmtoffset', 0), dt.timezone.utc).date().isoformat()
        prev = [k for k in ks if k < today_local]
        if prev: latest['p'][back[ys]][1] = c[prev[-1]]
# daily (최근 62일, 날짜별 종가; 빈 날은 앱이 앞값으로 채움)
daily = rd('daily.json', {'d': [], 'c': {}})
table = {k: dict(zip(daily['d'], v)) for k, v in daily['c'].items()}
for ys, r in res.items():
    row = table.setdefault(back[ys], {})
    for d, c in closes(r).items():
        if d < target and row.get(d) is None: row[d] = c
    if mode == 'midnight' and back[ys] in latest['p']: row[target] = latest['p'][back[ys]][0]
dates = sorted({d for row in table.values() for d, v in row.items() if v is not None})[-62:]
wr('daily.json', {'d': dates, 'c': {k: [row.get(d) for d in dates] for k, row in table.items() if any(row.get(d) is not None for d in dates)}})
# monthly (월말 값)
monthly = rd('monthly.json', {}) if mode != 'bootstrap' else {}
if mode == 'bootstrap':
    for ys, r in spark(allsyms, '2y', '1mo').items():
        q = (r.get('indicators', {}).get('quote') or [{}])[0].get('close') or []
        for t, c in zip(r.get('timestamp') or [], q):   # 월봉 타임스탬프는 월초 → UTC+12h로 그 달을 잡는다
            if c is not None: monthly.setdefault(dt.datetime.fromtimestamp(t + 43200, dt.timezone.utc).strftime('%Y-%m'), {})[back[ys]] = round(c, 4)
mon = target[:7] if mode == 'midnight' else now.date().isoformat()[:7]
for k, v in latest['p'].items(): monthly.setdefault(mon, {})[k] = v[0]
wr('monthly.json', dict(sorted(monthly.items())[-36:]))
wr('latest.json', latest)
print(f'mode={mode} target={target} got={len(latest["p"])}/{len(allsyms)} days={len(dates)} months={len(monthly)}')

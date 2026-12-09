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
# ---- 코인: 업비트 원화 마켓 (코드 'KRW-BTC', 시장 'CC') ----
def upbit(path):
    for attempt in range(4):
        try:
            r = urllib.request.Request('https://api.upbit.com/v1/' + path, headers={'User-Agent': 'Mozilla/5.0', 'Accept': 'application/json'})
            return json.load(urllib.request.urlopen(r, timeout=20))
        except Exception as e:
            err = e; time.sleep(1 + attempt * 2)
    print('upbit fail', path, err); return None
coin = {}   # code -> {'p','pc','d':{date:close},'m':{ym:close}}
mk = upbit('market/all?isDetails=false')
if mk:
    mk = [m for m in mk if m['market'].startswith('KRW-')]
    have = rd('daily.json', {'c': {}})['c']; havem = {k for v in rd('monthly.json', {}).values() for k in v}
    codes = [m['market'] for m in mk]
    for i in range(0, len(codes), 100):
        for t in upbit('ticker?markets=' + ','.join(codes[i:i + 100])) or []:
            coin[t['market']] = {'p': t['trade_price'], 'pc': t['prev_closing_price'], 'v': t.get('acc_trade_price_24h') or 0, 'd': {}, 'm': {}}
    mk.sort(key=lambda m: -coin.get(m['market'], {}).get('v', 0))   # 거래 많은 코인부터 검색되게
    stocks = [r for r in stocks if r[2] != 'CC'] + [[m['market'], m['korean_name'], 'CC', 'C', m['market'][4:] + ' ' + m.get('english_name', '')] for m in mk]
    wr('stocks.json', stocks)
    for c in codes:
        if c not in coin: continue
        n = 62 if (mode == 'bootstrap' or c not in have) else 4
        for k in upbit(f'candles/days?market={c}&count={n}') or []:
            coin[c]['d'][k['candle_date_time_kst'][:10]] = k['trade_price']
        time.sleep(0.12)
        if mode == 'bootstrap' or c not in havem:
            for k in upbit(f'candles/months?market={c}&count=24') or []:
                coin[c]['m'][k['candle_date_time_kst'][:7]] = k['trade_price']
            time.sleep(0.12)
ysym = {'USDKRW': 'KRW=X'}
for code, name, mkt, typ, alias in stocks:
    if mkt == 'CC': continue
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
# 하루 기록값은 낮 12시 시세(사용자 결정 2026-12-09): 낮 실행이 오늘 칸을 채우고, 밤 실행은 빈 날만 종가로 메운다
allsyms = list(back.keys())
res = spark(allsyms, '3mo' if mode == 'bootstrap' else '5d', '1d')
# latest
latest = {'t': now.isoformat(timespec='minutes'), 'p': {}}
for ys, r in res.items():
    m = r['meta']; p = m.get('regularMarketPrice')
    if p is None: continue
    latest['p'][back[ys]] = [round(p, 4), round(m.get('chartPreviousClose') or p, 4) if mode != 'bootstrap' else round(p, 4)]
for c, v in coin.items(): latest['p'][c] = [v['p'], v['pc']]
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
    if mode == 'noon' and back[ys] in latest['p']: row[target] = latest['p'][back[ys]][0]
for c, v in coin.items():   # 빈 날은 업비트 일봉(오전 9시 마감) 값, 낮 12시 실행이면 그 시각 값
    row = table.setdefault(c, {})
    for d, x in v['d'].items():
        if d < target and row.get(d) is None: row[d] = x
    if mode == 'noon': row[target] = v['p']
dates = sorted({d for row in table.values() for d, v in row.items() if v is not None})[-62:]
wr('daily.json', {'d': dates, 'c': {k: [row.get(d) for d in dates] for k, row in table.items() if any(row.get(d) is not None for d in dates)}})
# monthly (월말 값)
monthly = rd('monthly.json', {}) if mode != 'bootstrap' else {}
if mode == 'bootstrap':
    for ys, r in spark(allsyms, '2y', '1mo').items():
        q = (r.get('indicators', {}).get('quote') or [{}])[0].get('close') or []
        for t, c in zip(r.get('timestamp') or [], q):   # 월봉 타임스탬프는 월초 → UTC+12h로 그 달을 잡는다
            if c is not None: monthly.setdefault(dt.datetime.fromtimestamp(t + 43200, dt.timezone.utc).strftime('%Y-%m'), {})[back[ys]] = round(c, 4)
for c, v in coin.items():
    for ym, x in v['m'].items():
        if ym < now.date().isoformat()[:7]: monthly.setdefault(ym, {}).setdefault(c, x)
mon = target[:7] if mode == 'midnight' else now.date().isoformat()[:7]
for k, v in latest['p'].items(): monthly.setdefault(mon, {})[k] = v[0]
wr('monthly.json', dict(sorted(monthly.items())[-36:]))
wr('latest.json', latest)
print(f'coins={len(coin)}')
print(f'mode={mode} target={target} got={len(latest["p"])}/{len(allsyms)} days={len(dates)} months={len(monthly)}')

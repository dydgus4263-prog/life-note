# 종목 검색 목록 만들기: KRX 주식(GitHub FinanceData 캐시) + 국내 ETF(네이버) + 미국 주식(rreichel3) + 인기 미국 종목/ETF 한글 별칭
import json, csv, re, sys
rows = []
for r in csv.DictReader(open(sys.argv[1], encoding='utf-8-sig')):
    m = {'KOSPI': 'KS', 'KOSDAQ': 'KQ', 'KOSDAQ GLOBAL': 'KQ'}.get(r['Market'])
    if m: rows.append([r['Code'], r['Name'], m, 'S', ''])
etf = json.loads(open(sys.argv[2], 'rb').read().decode('euc-kr', 'ignore'))['result']['etfItemList']
etf.sort(key=lambda e: -(e.get('marketSum') or 0))
rows += [[e['itemcode'], e['itemname'], 'KS', 'E', ''] for e in etf]
alias = {'AAPL':'애플','MSFT':'마이크로소프트','NVDA':'엔비디아','GOOGL':'알파벳 A 구글','GOOG':'알파벳 C 구글','AMZN':'아마존','META':'메타 페이스북','TSLA':'테슬라','AVGO':'브로드컴','TSM':'TSMC 대만반도체','NFLX':'넷플릭스','AMD':'AMD','INTC':'인텔','MU':'마이크론','PLTR':'팔란티어','QCOM':'퀄컴','ORCL':'오라클','CRM':'세일즈포스','ADBE':'어도비','COST':'코스트코','KO':'코카콜라','PEP':'펩시','MCD':'맥도날드','SBUX':'스타벅스','NKE':'나이키','DIS':'디즈니','JPM':'JP모건','BAC':'뱅크오브아메리카','V':'비자','MA':'마스터카드','BRK-B':'버크셔해서웨이 B','JNJ':'존슨앤드존슨','PFE':'화이자','LLY':'일라이릴리','NVO':'노보노디스크','UNH':'유나이티드헬스','WMT':'월마트','XOM':'엑슨모빌','CVX':'셰브론','O':'리얼티인컴','IONQ':'아이온큐','RKLB':'로켓랩','SMCI':'슈퍼마이크로','ARM':'ARM 암홀딩스','ASML':'ASML','COIN':'코인베이스','MSTR':'마이크로스트래티지 스트래티지','UBER':'우버','ABNB':'에어비앤비','SHOP':'쇼피파이','SNOW':'스노우플레이크','PYPL':'페이팔','BA':'보잉','GE':'GE','F':'포드','GM':'GM 제너럴모터스','RIVN':'리비안','LCID':'루시드','NIO':'니오','BABA':'알리바바','CPNG':'쿠팡','SONY':'소니','TM':'도요타','HOOD':'로빈후드','SOFI':'소파이','DELL':'델','HPQ':'HP','IBM':'IBM','CSCO':'시스코','TXN':'텍사스인스트루먼트','AMAT':'어플라이드머티리얼즈','LRCX':'램리서치','KLAC':'KLA','WDC':'웨스턴디지털','STX':'씨게이트','SNDK':'샌디스크','VST':'비스트라','CEG':'컨스텔레이션에너지','OKLO':'오클로','SMR':'뉴스케일파워','IREN':'아이렌','CRWV':'코어위브','NBIS':'네비우스','CIFR':'사이퍼마이닝','APLD':'어플라이드디지털','MARA':'마라홀딩스','RIOT':'라이엇플랫폼','HIMS':'힘스앤허스','ACHR':'아처에비에이션','JOBY':'조비에비에이션','ASTS':'AST스페이스모바일','QBTS':'디웨이브퀀텀','RGTI':'리게티컴퓨팅','CRCL':'서클','TEM':'템퍼스AI','APP':'앱러빈','ANET':'아리스타네트웍스','VRT':'버티브','LLY':'일라이릴리'}
etfs = {'SPY':'SPDR S&P500 ETF','VOO':'뱅가드 S&P500 ETF','IVV':'아이셰어즈 S&P500 ETF','QQQ':'인베스코 나스닥100 ETF','QQQM':'인베스코 나스닥100 ETF','VTI':'뱅가드 미국전체시장 ETF','SCHD':'슈왑 미국배당 ETF','JEPI':'JP모건 커버드콜 ETF','JEPQ':'JP모건 나스닥 커버드콜 ETF','SOXX':'아이셰어즈 반도체 ETF','SMH':'반에크 반도체 ETF','SOXL':'디렉시온 반도체 3배 ETF','SOXS':'디렉시온 반도체 인버스 3배 ETF','TQQQ':'프로셰어즈 나스닥 3배 ETF','SQQQ':'프로셰어즈 나스닥 인버스 3배 ETF','UPRO':'프로셰어즈 S&P500 3배 ETF','TLT':'아이셰어즈 미국 장기국채 ETF','TMF':'디렉시온 장기국채 3배 ETF','DIA':'다우존스 ETF','IWM':'러셀2000 ETF','VYM':'뱅가드 고배당 ETF','DGRO':'아이셰어즈 배당성장 ETF','GLD':'SPDR 금 ETF','IAU':'아이셰어즈 금 ETF','SLV':'아이셰어즈 은 ETF','ARKK':'ARK 혁신 ETF','XLK':'기술주 섹터 ETF','XLE':'에너지 섹터 ETF','XLF':'금융 섹터 ETF','XLV':'헬스케어 섹터 ETF','VNQ':'뱅가드 리츠 ETF','BND':'뱅가드 채권 ETF','IBIT':'아이셰어즈 비트코인 ETF','ETHA':'아이셰어즈 이더리움 ETF','NVDL':'엔비디아 2배 ETF','TSLL':'테슬라 2배 ETF','CONL':'코인베이스 2배 ETF','DRAM':'라운드힐 메모리 반도체 DRAM ETF','RAM':'라운드힐 DRAM 2배 ETF','URA':'우라늄 ETF','URNM':'우라늄 채굴 ETF','QYLD':'나스닥 커버드콜 ETF','SPLG':'SPDR S&P500 저비용 ETF','VGT':'뱅가드 정보기술 ETF','VEA':'뱅가드 선진국 ETF','VWO':'뱅가드 신흥국 ETF','EWY':'아이셰어즈 한국 ETF','FNGU':'FANG+ 3배 ETN','BITX':'비트코인 2배 ETF','MAGS':'매그니피센트7 ETF','BOTZ':'로봇 AI ETF','ITA':'방산 ETF','XBI':'바이오 ETF','IGV':'소프트웨어 ETF'}
seen = set()
def clean(n):
    n = re.sub(r'\s+(Common Stock|Ordinary Shares|Class [A-C] .*|American Depositary Shares.*|Depositary Shares.*|Common Shares.*|Units?|Warrants?.*)$', '', n, flags=re.I)
    return n.strip()
us = []
for x in ['nasdaq', 'nyse', 'amex']:
    for r in json.load(open(f'{sys.argv[3]}/us_{x}.json')):
        s = r['symbol'].strip().replace('/', '-').replace('^', '-P')
        if not s or s in seen or re.search(r'(Warrant|Right|Unit|Preferred|Depositary Shares, each)', r['name'], re.I): continue
        seen.add(s); us.append((float(r.get('marketCap') or 0), [s, clean(r['name']), 'US', 'S', alias.get(s, '')]))
us.sort(key=lambda t: -t[0])
for s, k in etfs.items():
    if s not in seen: seen.add(s); us.insert(0, (0, [s, s, 'US', 'E', k]))
    else:
        for _, row in us:
            if row[0] == s: row[3] = 'E'; row[4] = k
rows += [r for _, r in us]
json.dump(rows, open(sys.argv[4], 'w'), ensure_ascii=False, separators=(',', ':'))
print(len(rows), 'rows')

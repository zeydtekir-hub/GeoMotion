import json
import math
import subprocess
import sys
import tempfile
from collections import defaultdict
from multiprocessing import Pool
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GEO = ROOT / 'shared/assets/geo'
OUT = GEO / 'flags'
HERE = Path(__file__).resolve().parent
FOUND = json.loads((HERE / 'history_flags.json').read_text())
WIDTH, HEIGHT = 1200, 900
LAST = 2012


def svg(body, w=4, h=3):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" preserveAspectRatio="none">{body}</svg>'


def rect(x, y, w, h, colour):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{colour}"/>'


def rows(*colours, parts=None):
    parts = parts or [1] * len(colours)
    unit, y, out = 3 / sum(parts), 0, ''
    for colour, part in zip(colours, parts):
        out += rect(0, round(y, 4), 4, round(part * unit + 0.002, 4), colour)
        y += part * unit
    return out


def columns(*colours):
    w = 4 / len(colours)
    return ''.join(rect(round(i * w, 4), 0, round(w + 0.002, 4), 3, c) for i, c in enumerate(colours))


def star(x, y, r, colour, points=5, inner=0.382, turn=-90):
    spots = []
    for i in range(points * 2):
        a, reach = math.radians(turn + i * 180 / points), r if i % 2 == 0 else r * inner
        spots.append(f'{x + reach * math.cos(a):.4f},{y + reach * math.sin(a):.4f}')
    return f'<polygon points="{" ".join(spots)}" fill="{colour}"/>'


def crescent(x, y, r, colour, ground):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{colour}"/><circle cx="{x + r * 0.25}" cy="{y}" r="{r * 0.8}" fill="{ground}"/>'


def cross(ground, colour, x=2, wide=0.6):
    return rect(0, 0, 4, 3, ground) + rect(x - wide / 2, 0, wide, 3, colour) + rect(0, 1.5 - wide / 2, 4, wide, colour)


def america(stars, stripes=13):
    out = ''.join(rect(0, round(i * 3 / stripes, 4), 4, round(3 / stripes + 0.002, 4), '#b22234' if i % 2 == 0 else '#fff') for i in range(stripes))
    high = 3 * (8 if stripes == 15 else 7) / stripes
    out += rect(0, 0, 1.7, high, '#3c3b6e')
    if stars == [13]:
        spots = [(0.85 + 0.55 * math.sin(i * math.tau / 13), high / 2 - 0.55 * math.cos(i * math.tau / 13)) for i in range(13)]
        return out + ''.join(star(x, y, 0.1, '#fff') for x, y in spots)
    step, most = high / len(stars), max(stars)
    for r, count in enumerate(stars):
        gap = 1.7 / most
        for c in range(count):
            out += star(0.85 + (c - (count - 1) / 2) * gap, step * (r + 0.5), min(step, gap) * 0.4, '#fff')
    return out


LILY = ('<path id="lily" d="M0,-1C.28,-.62 .34,-.36 .13,.12L-.13,.12C-.34,-.36 -.28,-.62 0,-1ZM.2,.12C.2,-.3 .5,-.55 .78,-.36C.98,-.2 .9,.08 .66,.1C.74,-.1 .56,-.18 .46,.12Z'
        'M-.2,.12C-.2,-.3 -.5,-.55 -.78,-.36C-.98,-.2 -.9,.08 -.66,.1C-.74,-.1 -.56,-.18 -.46,.12ZM-.5,.16H.5V.3H-.5ZM-.13,.34H.13C.12,.55 .18,.68 .32,.78C.16,.82 .06,.78 0,.96C-.06,.78 -.16,.82 -.32,.78C-.18,.68 -.12,.55 -.13,.34Z"/>')


def lilies():
    return f'<defs>{LILY}</defs>' + rect(0, 0, 4, 3, '#21468b') + ''.join(f'<use href="#lily" transform="translate({x},{y})scale(.62)" fill="#f6c500"/>' for x, y in ((1.15, 0.9), (2.85, 0.9), (2, 2.1)))


def burgundy():
    def saw(turn):
        out, up = '', []
        n = 13
        for i in range(n):
            x = -2.7 + i * 5.4 / n
            up.append((x, -0.1)); up.append((x + 0.12, -0.27)); up.append((x + 0.25, -0.1))
        down = [(-x, -y) for x, y in up]
        return f'<polygon transform="translate(2,1.5)rotate({turn})" points="{" ".join(f"{x:.3f},{y:.3f}" for x, y in up + down)}" fill="#c8102e"/>'
    return rect(0, 0, 4, 3, '#fff') + saw(36.87) + saw(-36.87)


def union():
    return (rect(0, 0, 4, 3, '#012169') + '<path d="M0,0L4,3M4,0L0,3" stroke="#fff" stroke-width=".6"/>'
            + rect(1.5, 0, 1, 3, '#fff') + rect(0, 1, 4, 1, '#fff') + rect(1.7, 0, 0.6, 3, '#c8102e') + rect(0, 1.2, 4, 0.6, '#c8102e'))


def soviet():
    gold = '#ffd700'
    return (rect(0, 0, 4, 3, '#cc0000') + star(0.95, 0.42, 0.2, gold) + star(0.95, 0.42, 0.12, '#cc0000')
            + f'<g transform="translate(.95,1.05)" fill="none" stroke="{gold}" stroke-width=".1">'
            '<path d="M.02,-.36C.42,-.28 .48,.2 .1,.3C-.08,.34 -.22,.28 -.32,.18"/><path d="M-.3,.16L-.42,.34" stroke-width=".13"/>'
            '<path d="M-.22,-.16L.36,.38" stroke-width=".09"/><path d="M-.36,-.12L-.1,-.34" stroke-width=".16"/></g>')


def ottoman():
    red = '#e30a17'
    return rect(0, 0, 4, 3, red) + crescent(1.5, 1.5, 0.78, '#fff', red) + star(2.52, 1.5, 0.4, '#fff', turn=180)


def egypt():
    green = '#00713d'
    return rect(0, 0, 4, 3, green) + crescent(1.75, 1.5, 0.95, '#fff', green) + ''.join(star(x, y, 0.2, '#fff') for x, y in ((2.1, 1.02), (2.1, 1.98), (2.5, 1.5)))


def savoyard():
    return (columns('#009246', '#fff', '#ce2b37') + '<path d="M1.48,.85H2.52V1.6C2.52,1.95 2.3,2.15 2,2.28C1.7,2.15 1.48,1.95 1.48,1.6Z" fill="#fff" stroke="#003da5" stroke-width=".12"/>'
            '<path d="M1.54,.91H1.87V1.4H1.54ZM2.13,.91H2.46V1.4H2.13ZM1.54,1.64H1.87V2.13C1.68,2.03 1.54,1.87 1.54,1.64ZM2.46,1.64H2.13V2.13C2.32,2.03 2.46,1.87 2.46,1.64Z" fill="#ce2b37"/>')


def free_state():
    stripes = ''.join(rect(0, round(i * 3 / 7, 4), 4, round(3 / 7 + 0.002, 4), '#fff' if i % 2 == 0 else '#ff7f00') for i in range(7))
    canton = ''.join(rect(0, round(i * 3 / 7, 4), 1.5, round(3 / 7 + 0.002, 4), c) for i, c in enumerate(('#ae1c28', '#fff', '#21468b')))
    return stripes + canton


def unknown():
    return rect(0, 0, 4, 3, '#929292') + ('<g transform="translate(2 1.5) scale(.001557) translate(-966 -979)" fill="#fff"><path d="M600 492C662 380 752 324 934 324C1168 324 1332 490 1332 640'
                                           'C1332 782 1310 838 1204 930C1166 962 1140 980 1110 1004C1054 1054 1068 1090 1072 1168L770 1169C766 1140 768 1122 768 1096C770 948 838 880 988 776'
                                           'C1020 752 1039 728 1039 696C1036 628 984 599 918 599C824 600 750 654 714 729Z"/><ellipse cx="922" cy="1458" rx="188" ry="176"/></g>')


DRAWN = {
    'unknown': (unknown, 'Unbekannt', 'Unknown', 'Bilinmiyor', 'غير معروف'),
    'ottoman': (ottoman, 'Osmanisches Reich', 'Ottoman Empire', 'Osmanlı İmparatorluğu', 'الدولة العثمانية'),
    'german-empire': (lambda: rows('#000', '#fff', '#dd0000'), 'Deutsches Kaiserreich', 'German Empire', 'Alman İmparatorluğu', 'الإمبراطورية الألمانية'),
    'habsburg': (lambda: rows('#000', '#fcd116'), 'Habsburger Schwarz-Gelb', 'Habsburg black and yellow', 'Habsburg siyah-sarı', 'هابسبورغ'),
    'russia-1858': (lambda: rows('#000', '#ffcd00', '#fff'), 'Russisches Kaiserreich 1858–1896', 'Russian Empire 1858–1896', 'Rus İmparatorluğu 1858–1896', 'الإمبراطورية الروسية'),
    'ussr': (soviet, 'Sowjetunion', 'Soviet Union', 'Sovyetler Birliği', 'الاتحاد السوفيتي'),
    'france-lilies': (lilies, 'Königreich Frankreich', 'Kingdom of France', 'Fransa Krallığı', 'مملكة فرنسا'),
    'france-1814': (lambda: rect(0, 0, 4, 3, '#fff'), 'Frankreich 1814–1830', 'France 1814–1830', 'Fransa 1814–1830', 'فرنسا 1814–1830'),
    'gb-1606': (union, 'Großbritannien bis 1800', 'Great Britain until 1800', 'Büyük Britanya (1800’e kadar)', 'بريطانيا العظمى حتى 1800'),
    'us-1777': (lambda: america([13]), 'USA mit 13 Sternen', 'United States, 13 stars', 'ABD, 13 yıldız', 'الولايات المتحدة، 13 نجمة'),
    'us-1795': (lambda: america([3, 3, 3, 3, 3], 15), 'USA mit 15 Sternen', 'United States, 15 stars', 'ABD, 15 yıldız', 'الولايات المتحدة، 15 نجمة'),
    'us-1867': (lambda: america([8, 7, 7, 7, 8]), 'USA mit 37 Sternen', 'United States, 37 stars', 'ABD, 37 yıldız', 'الولايات المتحدة، 37 نجمة'),
    'us-1877': (lambda: america([8, 7, 8, 7, 8]), 'USA mit 38 Sternen', 'United States, 38 stars', 'ABD, 38 yıldız', 'الولايات المتحدة، 38 نجمة'),
    'us-1896': (lambda: america([8, 7, 8, 7, 8, 7]), 'USA mit 45 Sternen', 'United States, 45 stars', 'ABD, 45 yıldız', 'الولايات المتحدة، 45 نجمة'),
    'us-1912': (lambda: america([8] * 6), 'USA mit 48 Sternen', 'United States, 48 stars', 'ABD, 48 yıldız', 'الولايات المتحدة، 48 نجمة'),
    'china-1912': (lambda: rows('#df1b12', '#ffb600', '#01639d', '#fff', '#000'), 'China 1912–1928', 'China 1912–1928', 'Çin 1912–1928', 'الصين 1912–1928'),
    'italy-1861': (savoyard, 'Königreich Italien', 'Kingdom of Italy', 'İtalya Krallığı', 'مملكة إيطاليا'),
    'burgundy': (burgundy, 'Spanisches Reich (Burgunderkreuz)', 'Spanish Empire (Cross of Burgundy)', 'İspanyol İmparatorluğu', 'الإمبراطورية الإسبانية'),
    'spain-civil': (lambda: rows('#aa151b', '#f1bf00', '#aa151b', parts=[1, 2, 1]), 'Spanien ohne Wappen', 'Spain without arms', 'İspanya (armasız)', 'إسبانيا بدون شعار'),
    'spain-1931': (lambda: rows('#e2001a', '#f7d417', '#5b2a6f'), 'Spanische Republik', 'Spanish Republic', 'İspanya Cumhuriyeti', 'الجمهورية الإسبانية'),
    'prince': (lambda: rows('#ff7f00', '#fff', '#21468b'), 'Prinzenflagge', "Prince's Flag", 'Prens Bayrağı', 'علم الأمير'),
    'greece-1822': (lambda: cross('#0d5eaf', '#fff'), 'Griechenland bis 1978', 'Greece until 1978', 'Yunanistan (1978’e kadar)', 'اليونان حتى 1978'),
    'yugoslavia-1918': (lambda: rows('#003893', '#fff', '#de0000'), 'Königreich Jugoslawien', 'Kingdom of Yugoslavia', 'Yugoslavya Krallığı', 'مملكة يوغوسلافيا'),
    'yugoslavia-1946': (lambda: rows('#003893', '#fff', '#de0000') + star(2, 1.5, 0.95, '#fcd115') + star(2, 1.5, 0.82, '#de0000'), 'Sozialistisches Jugoslawien', 'Socialist Yugoslavia', 'Sosyalist Yugoslavya', 'يوغوسلافيا الاشتراكية'),
    'serbia-civil': (lambda: rows('#c6363c', '#0c4076', '#fff'), 'Serbien ohne Wappen', 'Serbia without arms', 'Sırbistan (armasız)', 'صربيا بدون شعار'),
    'prussia': (lambda: rows('#000', '#fff'), 'Preußen', 'Prussia', 'Prusya', 'بروسيا'),
    'bavaria': (lambda: rows('#fff', '#0098d4'), 'Bayern', 'Bavaria', 'Bavyera', 'بافاريا'),
    'saxony': (lambda: rows('#fff', '#008000'), 'Sachsen', 'Saxony', 'Saksonya', 'ساكسونيا'),
    'hanover': (lambda: rows('#ffd700', '#fff'), 'Hannover', 'Hanover', 'Hannover', 'هانوفر'),
    'savoy': (lambda: cross('#c8102e', '#fff'), 'Savoyen', 'Savoy', 'Savoya', 'سافوي'),
    'teutonic': (lambda: cross('#fff', '#000'), 'Deutscher Orden', 'Teutonic Order', 'Töton Şövalyeleri', 'فرسان تيوتون'),
    'kalmar': (lambda: cross('#ffcd00', '#c8102e', x=1.5), 'Kalmarer Union', 'Kalmar Union', 'Kalmar Birliği', 'اتحاد كالمار'),
    'papal-1808': (lambda: columns('#ffe000', '#fff'), 'Kirchenstaat', 'Papal States', 'Papalık Devleti', 'الدولة البابوية'),
    'transvaal': (lambda: rows('#c8102e', '#fff', '#21468b') + rect(0, 0, 1, 3, '#007749'), 'Transvaal', 'Transvaal', 'Transvaal', 'ترانسفال'),
    'orange-free-state': (free_state, 'Oranje-Freistaat', 'Orange Free State', 'Orange Özgür Devleti', 'دولة أورانج الحرة'),
    'belgian-congo': (lambda: rect(0, 0, 4, 3, '#4189dd') + star(2, 1.5, 0.95, '#ffd900'), 'Belgisch-Kongo', 'Belgian Congo', 'Belçika Kongosu', 'الكونغو البلجيكية'),
    'egypt-1922': (egypt, 'Königreich Ägypten', 'Kingdom of Egypt', 'Mısır Krallığı', 'مملكة مصر'),
    'ethiopia-plain': (lambda: rows('#078930', '#fcdd09', '#da121a'), 'Äthiopien ohne Wappen', 'Ethiopia without arms', 'Etiyopya (armasız)', 'إثيوبيا بدون شعار'),
    'libya-1977': (lambda: rect(0, 0, 4, 3, '#009000'), 'Libyen 1977–2011', 'Libya 1977–2011', 'Libya 1977–2011', 'ليبيا 1977–2011'),
}

EXTRA = {'gb-eng': ('England', 'England', 'İngiltere', 'إنجلترا'), 'gb-sct': ('Schottland', 'Scotland', 'İskoçya', 'اسكتلندا'), 'gb-wls': ('Wales', 'Wales', 'Galler', 'ويلز'),
         'eu': ('Europäische Union', 'European Union', 'Avrupa Birliği', 'الاتحاد الأوروبي'), 'un': ('Vereinte Nationen', 'United Nations', 'Birleşmiş Milletler', 'الأمم المتحدة')}

SINCE = {code: year for year, codes in {
    1300: 'dk', 1530: 'se', 1815: 'ch',
    1871: 'fr nl be ch ar bo cl co cr do ec gt hn lr pe py uy lu ro jp mx ht', 1878: 'bg to', 1900: 'br', 1914: 'fr no pt au nz cu pa ni',
    1920: 'pl fi is at ee lv lt hu ma th sv', 1930: 'tr', 1938: 'ie', 1945: 'sa', 1960: 'il in pk id ph cn it ng so ci td ne ga cg jo tn cy lb gh sn mg tg cf gn kr kp vn',
    2000: 'hk mo by ba et sc er mk', 2004: 'ge', 2010: 'rs me ve cd rw', 2012: 'mw'}.items() for code in codes.split()}
NEVER = {'af', 'iq', 'km', 'mm', 'ls', 'tm'}

ALIAS = {'Congo': 'cg', 'Ivory Coast': 'ci', 'Swaziland': 'sz', 'Gambia, The': 'gm', 'United States': 'us', 'Trinidad': 'tt', "Korea, Democratic People's Republic of": 'kp',
         'Korea, Republic of': 'kr', 'Tanzania, United Republic of': 'tz', 'Turkey': 'tr', 'Republic of Turkey': 'tr', 'Byelarus': 'by', 'Czech Republic': 'cz', 'Macedonia': 'mk',
         'French Guiana': 'fr', 'Guadeloupe': 'fr', 'Martinique': 'fr', 'Saint Barthelemy': 'fr', 'Wallis and Futuna Islands': 'fr', 'Zaire': 'cd', 'West Germany': 'de'}

COMMONS = {
    'austria-hungary': ('Österreich-Ungarn', 'Austria-Hungary', 'Avusturya-Macaristan', 'النمسا-المجر'),
    'brazil-1870': ('Kaiserreich Brasilien', 'Empire of Brazil', 'Brezilya İmparatorluğu', 'إمبراطورية البرازيل'),
    'canada-1868': ('Kanada (1868)', 'Canada (1868)', 'Kanada (1868)', 'كندا (1868)'),
    'canada-1921': ('Kanada (1921)', 'Canada (1921)', 'Kanada (1921)', 'كندا (1921)'),
    'canada-1957': ('Kanada (1957)', 'Canada (1957)', 'Kanada (1957)', 'كندا (1957)'),
    'qing': ('Qing-Reich', 'Qing Empire', 'Çing İmparatorluğu', 'إمبراطورية تشينغ'),
    'gdr': ('DDR', 'East Germany', 'Doğu Almanya', 'ألمانيا الشرقية'),
    'hawaii': ('Hawaii', 'Hawaii', 'Hawaii', 'هاواي'),
    'venice': ('Republik Venedig', 'Republic of Venice', 'Venedik Cumhuriyeti', 'جمهورية البندقية'),
    'portugal-1830': ('Portugal (1830)', 'Portugal (1830)', 'Portekiz (1830)', 'البرتغال (1830)'),
    'portugal-1521': ('Portugal (1521)', 'Portugal (1521)', 'Portekiz (1521)', 'البرتغال (1521)'),
    'portugal-1640': ('Portugal (1640)', 'Portugal (1640)', 'Portekiz (1640)', 'البرتغال (1640)'),
    'siam-1855': ('Siam (1855)', 'Siam (1855)', 'Siyam (1855)', 'سيام (1855)'),
    'tibet': ('Tibet', 'Tibet', 'Tibet', 'التبت'),
    'iran-1933': ('Iran (1933)', 'Iran (1933)', 'İran (1933)', 'إيران (1933)'),
    'persia-1907': ('Persien (1907)', 'Persia (1907)', 'İran (1907)', 'بلاد فارس (1907)'),
    'south-africa-1928': ('Südafrika (1928)', 'South Africa (1928)', 'Güney Afrika (1928)', 'جنوب أفريقيا (1928)'),
    'afghanistan-1931': ('Afghanistan (1931)', 'Afghanistan (1931)', 'Afganistan (1931)', 'أفغانستان (1931)'),
    'hungary-1915': ('Königreich Ungarn', 'Kingdom of Hungary', 'Macaristan Krallığı', 'مملكة المجر'),
    'iraq-1959': ('Irak (1959)', 'Iraq (1959)', 'Irak (1959)', 'العراق (1959)'),
    'korea-1899': ('Kaiserreich Korea', 'Korean Empire', 'Kore İmparatorluğu', 'الإمبراطورية الكورية'),
    'two-sicilies': ('Beide Sizilien', 'Two Sicilies', 'İki Sicilya', 'الصقليتان'),
    'zanzibar': ('Sultanat Sansibar', 'Sultanate of Zanzibar', 'Zanzibar Sultanlığı', 'سلطنة زنجبار'),
    'uar': ('Syrien (1980) / Vereinigte Arabische Republik', 'Syria (1980) / United Arab Republic', 'Suriye (1980) / Birleşik Arap Cumhuriyeti', 'سوريا (1980) / الجمهورية العربية المتحدة'),
    'golden-horde': ('Goldene Horde', 'Golden Horde', 'Altın Orda', 'القبيلة الذهبية'),
    'safavid': ('Safawidenreich', 'Safavid Empire', 'Safevî Devleti', 'الدولة الصفوية'),
    'egypt-1882': ('Ägypten (1882)', 'Egypt (1882)', 'Mısır (1882)', 'مصر (1882)'),
    'maratha': ('Maratha-Reich', 'Maratha Empire', 'Maratha İmparatorluğu', 'إمبراطورية المراثا'),
    'morocco-1666': ('Marokko (1666)', 'Morocco (1666)', 'Fas (1666)', 'المغرب (1666)'),
    'muscat': ('Maskat und Oman', 'Muscat and Oman', 'Maskat ve Umman', 'مسقط وعُمان'),
}

SPAN = {
    'France': [(1400, 1799, 'france-lilies'), (1800, 1814, 'fr'), (1815, 1830, 'france-1814'), (1831, LAST, 'fr')],
    'New France': [(1600, 1715, 'france-lilies')], 'Saint-Domingue': [(1700, 1783, 'france-lilies')],
    'United Kingdom': [(1707, 1800, 'gb-1606'), (1801, LAST, 'gb')], 'United Kingdom of Great Britain and Ireland': [(1801, 1930, 'gb')],
    'England': [(1200, 1500, 'gb-eng')], 'England and Ireland': [(1530, 1700, 'gb-eng')], 'Scotland': [(1400, 1700, 'gb-sct')], 'Genoa': [(1200, 1715, 'gb-eng')],
    'United States of America': [(1783, 1794, 'us-1777'), (1795, 1817, 'us-1795'), (1867, 1876, 'us-1867'), (1877, 1889, 'us-1877'), (1896, 1907, 'us-1896')],
    'United States': [(1795, 1817, 'us-1795'), (1912, 1958, 'us-1912'), (1960, LAST, 'us')],
    'Ottoman Empire': [(1400, 1922, 'ottoman')], 'Ottoman Sultanate': [(1920, 1922, 'ottoman')],
    'German Empire': [(1871, 1918, 'german-empire')], 'North German Confederation': [(1867, 1871, 'german-empire')],
    'Germany': [(1871, 1918, 'german-empire'), (1919, 1932, 'de'), (1990, LAST, 'de')], 'West Germany': [(1949, 1990, 'de')],
    'Prussia': [(1800, 1815, 'prussia')], 'East Prussia': [(1920, 1932, 'prussia')], 'Bavaria': [(1800, 1871, 'bavaria')], 'Saxony': [(1815, 1871, 'saxony')], 'Hanover': [(1783, 1815, 'hanover')],
    'Austrian Empire': [(1783, 1867, 'habsburg')], 'Austria Hungary': [(1867, 1918, 'austria-hungary')], 'Austro-Hungarian Empire': [(1867, 1918, 'austria-hungary')],
    'Austria': [(1920, 1930, 'at'), (1945, LAST, 'at')],
    'Russian Empire': [(1705, 1857, 'ru'), (1858, 1895, 'russia-1858'), (1896, 1917, 'ru')], 'Tsardom of Muscovy': [(1700, 1721, 'ru')], 'Russia': [(1991, LAST, 'ru')],
    'USSR': [(1923, 1991, 'ussr')], 'Italy': [(1861, 1945, 'italy-1861'), (1946, LAST, 'it')], 'Kingdom of Italy': [(1861, 1945, 'italy-1861')],
    'Kingdom of Sardinia': [(1700, 1815, 'savoy')], 'Savoy': [(1400, 1700, 'savoy')], 'Sardinia-Piedmont': [(1650, 1800, 'savoy')],
    'Spain': [(1506, 1715, 'burgundy'), (1785, 1930, 'spain-civil'), (1931, 1938, 'spain-1931'), (1939, 1977, 'spain-civil'), (1981, LAST, 'es')],
    'Viceroyalty of New Spain': [(1530, 1815, 'burgundy')], 'Viceroyalty of Peru': [(1542, 1815, 'burgundy')], 'Viceroyalty of New Granada': [(1717, 1815, 'burgundy')],
    'Habsburg Netherlands': [(1530, 1600, 'burgundy')], 'Dutch Republic': [(1570, 1649, 'prince'), (1650, 1795, 'nl')], 'Netherlands': [(1650, LAST, 'nl')],
    'Portugal': [(1521, 1578, 'portugal-1521'), (1640, 1706, 'portugal-1640'), (1830, 1910, 'portugal-1830'), (1911, LAST, 'pt')],
    'Kingdom of Brazil': [(1870, 1889, 'brazil-1870')], 'Canada': [(1868, 1920, 'canada-1868'), (1921, 1956, 'canada-1921'), (1957, 1964, 'canada-1957'), (1965, LAST, 'ca')],
    'Manchu Empire': [(1889, 1911, 'qing')], 'East Germany': [(1959, 1990, 'gdr')], 'Kingdom of Hawaii': [(1845, 1900, 'hawaii')], 'Venice': [(1650, 1797, 'venice')],
    'Tibet': [(1916, 1950, 'tibet')], 'Persia': [(1907, 1924, 'persia-1907')], 'Iran': [(1907, 1932, 'persia-1907'), (1933, 1963, 'iran-1933'), (1980, LAST, 'ir')],
    'Union of South Africa': [(1928, 1961, 'south-africa-1928')], 'South Africa': [(1928, 1993, 'south-africa-1928'), (1994, LAST, 'za')],
    'Afghanistan': [(1931, 1973, 'afghanistan-1931'), (2004, LAST, 'af')], 'Hungary': [(1919, 1945, 'hungary-1915'), (1957, LAST, 'hu')], 'Iraq': [(1959, 1963, 'iraq-1959'), (2008, LAST, 'iq')],
    'Korea': [(1899, 1910, 'korea-1899')], 'Mexico': [(1968, LAST, 'mx')], 'Kingdom of the Two Sicilies': [(1815, 1860, 'two-sicilies')],
    'Sultanate of Zanzibar': [(1861, 1963, 'zanzibar')], 'Sultinate of Zanzibar': [(1861, 1963, 'zanzibar')],
    'Syria': [(1958, 1960, 'uar'), (1980, 2012, 'uar')], 'Khanate of the Golden Horde': [(1300, 1300, 'golden-horde')], 'Safavid Empire': [(1576, 1732, 'safavid')],
    'Maratha': [(1674, 1818, 'maratha')], 'Maratha Confederacy': [(1674, 1818, 'maratha')], 'Morocco': [(1666, 1914, 'morocco-1666'), (1915, LAST, 'ma')],
    'Oman': [(1800, 1969, 'muscat'), (1995, LAST, 'om')], 'Muscat and Oman': [(1800, 1969, 'muscat')],
    'Swiss Confederation': [(1400, 1800, 'ch')], 'Switzerland': [(1815, LAST, 'ch')],
    'Denmark-Norway': [(1400, 1814, 'dk')], 'Kalmar Union': [(1397, 1523, 'kalmar')], 'Teutonic Knights': [(1200, 1525, 'teutonic')], 'Papal States': [(1808, 1870, 'papal-1808')],
    'Greece': [(1822, 1977, 'greece-1822'), (1978, LAST, 'gr')], 'Yugoslavia': [(1918, 1940, 'yugoslavia-1918'), (1945, 1991, 'yugoslavia-1946')],
    'Serbia': [(1871, 1918, 'serbia-civil'), (2010, LAST, 'rs')], 'Czechoslovakia': [(1920, 1992, 'cz')],
    'China': [(1912, 1928, 'china-1912'), (1929, 1948, 'tw'), (1949, LAST, 'cn')], 'Taiwan': [(1945, LAST, 'tw')],
    'Imperial Japan': [(1870, 1945, 'jp')], 'Empire of Japan': [(1870, 1945, 'jp')], 'Japan': [(1870, LAST, 'jp')], 'Japan (USA)': [(1945, 1945, 'jp')],
    'Siam': [(1917, 1939, 'th')], 'Rattanakosin Kingdom': [(1855, 1916, 'siam-1855'), (1917, 1939, 'th')], 'Transvaal': [(1857, 1902, 'transvaal')], 'Orange Free State': [(1857, 1902, 'orange-free-state')],
    'Belgian Congo': [(1908, 1960, 'belgian-congo')], 'Egypt': [(1882, 1913, 'egypt-1882'), (1922, 1957, 'egypt-1922'), (1958, 1971, 'uar'), (1984, LAST, 'eg')], 'Libya': [(1977, 2010, 'libya-1977'), (2011, LAST, 'ly'), (1951, 1968, 'ly')],
    'Ethiopia': [(1897, 1995, 'ethiopia-plain'), (1996, LAST, 'et')],
}

EMPIRE = {'United Kingdom': ['British', 'Ceylon', 'Cape Colony', 'Natal', 'Gold Coast', 'Anglo-Egyptian Sudan', 'Rhodesia', 'Trucial Oman', 'Malaya', 'Basutoland', 'Griqualand West', 'Lagos'],
          'France': ['French', 'Annam', 'Cochin China'], 'Netherlands': ['Dutch', 'Netherlands Indies'], 'Germany': ['German E. Africa', 'German South-West Africa', 'Kamerun', 'Togoland'],
          'Italy': ['Italian Somaliland'], 'Spain': ['Spanish', 'Rio De Oro'], 'Portugal': ['Portuguese']}
SINCE_EMPIRE = 1815
UNFLAGGED = {('Crimean Khanate', 0), ('Quebec', 0), ('Malabar', 0), ('Travancore', 0), ('Cochin', 0), ('Annam', 1815), ('Cochin China', 1815), ('Cambodia', 1938)}
RULERS = {'UK': 'United Kingdom', 'GB': 'United Kingdom', 'France': 'France', 'FR': 'France', 'Portugal': 'Portugal', 'Spain': 'Spain', 'Netherlands': 'Netherlands', 'Dutch': 'Netherlands',
          'USA': 'United States', 'USSR': 'USSR', 'Soviet': 'USSR', 'Italy': 'Italy', 'RU': 'Russian Empire', 'Austria': 'Austrian Empire', 'British Raj': 'United Kingdom', 'UK Lybia': 'United Kingdom'}


def flag(name, year, codes, ruler=''):
    if (name, 0) in UNFLAGGED or (name, year) in UNFLAGGED:
        return None
    for start, end, key in SPAN.get(name, []):
        if start <= year <= end:
            return key
    if name in SPAN:
        return None
    if name.endswith(')') and ' (' in name:
        other = RULERS.get(name.rsplit(' (', 1)[1][:-1])
        if other:
            return flag(other, year, codes)
    code = codes.get(name) or ALIAS.get(name)
    if code and code not in NEVER and year >= SINCE.get(code, 1994):
        return code
    if year >= SINCE_EMPIRE:
        for other, starts in EMPIRE.items():
            if any(name.startswith(start) for start in starts):
                return flag(other, year, codes)
    return flag(ruler, year, codes) if ruler and ruler != name and year < 1994 else None


def researched(name, year, first=False):
    return next((rule['key'] for rule in FOUND['rules'] if rule['name'] == name and rule['from'] <= year <= rule['to'] and rule.get('first', False) >= first), None)


def render(jobs):
    script = '''
const { chromium } = require('playwright'); const fs = require('fs');
(async () => {
  const jobs = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
  const browser = await chromium.launch();
  const next = async () => { const page = await browser.newPage({ viewport: { width: %d, height: %d } });
    for (let job; (job = jobs.pop());) {
      const data = 'data:image/' + (job[0].endsWith('.svg') ? 'svg+xml' : 'png') + ';base64,' + fs.readFileSync(job[0]).toString('base64');
      await page.setContent('<style>*{margin:0}img{width:100vw;height:100vh;display:block}</style><img src="' + data + '">');
      const ratio = await page.evaluate(async () => { const image = document.images[0]; await image.decode(); return image.naturalHeight / image.naturalWidth; });
      await page.setViewportSize({ width: %d, height: job[2] ? Math.round(%d * ratio) : %d });
      await page.screenshot({ path: job[1] });
    } };
  await Promise.all([1, 2, 3, 4].map(next));
  await browser.close();
})();''' % (WIDTH, HEIGHT, WIDTH, WIDTH, HEIGHT)
    with tempfile.TemporaryDirectory() as folder:
        (Path(folder) / 'run.js').write_text(script)
        (Path(folder) / 'jobs.json').write_text(json.dumps(jobs))
        subprocess.run(['node', f'{folder}/run.js', f'{folder}/jobs.json'], check=True)


def ground(image):
    width, height = image.size
    edge = {image.getpixel((x, y)) for x in range(2, width - 2, 4) for y in (2, height - 3)} | {image.getpixel((x, y)) for y in range(2, height - 2, 4) for x in (2, width - 3)}
    return edge.pop() if len(edge) == 1 else None


def emblem(image, plain):
    import numpy as np
    from PIL import Image
    pixels = np.asarray(image).astype(float)
    away = pixels - np.array(plain)
    alpha = np.clip((np.abs(away).max(axis=2) - 12) / 90, 0, 1)
    colour = np.clip(np.array(plain) + away / np.maximum(alpha, 1 / 255)[..., None], 0, 255)
    return Image.fromarray(np.dstack([np.where(alpha[..., None] < 1, colour, pixels), alpha * 255]).round().astype('uint8'), 'RGBA')


WHOLE = {'kz', 'lk', 'mv'}


def cut_out(picture):
    from PIL import Image
    image = Image.open(picture).convert('RGB')
    plain = ground(image)
    if not plain or picture.stem in WHOLE:
        return ''
    cut = emblem(image, plain)
    box = cut.getchannel('A').point(lambda a: 255 if a > 40 else 0).getbbox()
    if box and ((box[3] - box[1]) / image.height > 0.95 or (box[2] - box[0]) / image.width > 0.9 and (box[3] - box[1]) / image.height >= 0.9):
        return ''
    size = (0, 0)
    if box:
        cut = cut.crop((max(box[0] - 2, 0), max(box[1] - 2, 0), min(box[2] + 2, image.width), min(box[3] + 2, image.height)))
        cut.thumbnail((640, 640), Image.Resampling.LANCZOS)
        cut.quantize(255, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(OUT / 'emblems' / picture.name, optimize=True)
        size = cut.size
    return f'{picture.stem}\t#%02x%02x%02x\t{size[0]}\t{size[1]}\n' % plain


def emblems(pool):
    folder = OUT / 'emblems'
    folder.mkdir(exist_ok=True)
    for old in folder.glob('*.png'):
        old.unlink()
    (OUT / 'grounds.tsv').write_text(''.join(pool.map(cut_out, sorted(OUT.glob('*.png')), 4)))


def packed(picture):
    from PIL import Image
    Image.open(picture).convert('RGB').quantize(128, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(OUT / Path(picture).name, optimize=True)


def main(package, commons):
    codes, listed = {}, []
    shapes = Path(package) / 'flags/4x3'
    OUT.mkdir(exist_ok=True)
    for old in OUT.glob('*.*'):
        old.unlink()
    with tempfile.TemporaryDirectory() as folder:
        jobs = []
        for line in (GEO / 'countries.tsv').read_text().splitlines():
            cells = line.split('\t')
            key = cells[0].lower()
            if key and (shapes / f'{key}.svg').exists():
                codes[cells[3]] = key
                listed.append([key, *cells[2:6]])
                jobs.append([str(shapes / f'{key}.svg'), f'{folder}/{key}.png'])
        for key, names in EXTRA.items():
            listed.append([key, *names])
            jobs.append([str(shapes / f'{key}.svg'), f'{folder}/{key}.png'])
        for key, names in COMMONS.items():
            listed.append([key, *names])
            jobs.append([f'{commons}/{key}.svg', f'{folder}/{key}.png', True])
        for found in FOUND['flags']:
            key = found['key']
            listed.append([key, *(found[t] for t in ('de', 'en', 'tr', 'ar'))])
            own = HERE / 'flags' / f'{key}.svg'
            jobs.append([str(own if own.exists() else next(Path(commons).glob(f'{key}.*'))), f'{folder}/{key}.png', not own.exists()])
        for key, (draw, *names) in DRAWN.items():
            (Path(folder) / f'{key}.svg').write_text(svg(draw()))
            listed.append([key, *names])
            jobs.append([f'{folder}/{key}.svg', f'{folder}/{key}.png'])
        render(jobs)
        with Pool() as pool:
            pool.map(packed, [job[1] for job in jobs], 4)
            emblems(pool)
    (OUT / 'list.tsv').write_text(''.join('\t'.join(row) + '\n' for row in listed))
    found = defaultdict(dict)
    years = sorted(int(f.stem) for f in (GEO / 'history').glob('*.tsv'))
    for year in years:
        for line in (GEO / f'history/{year}.tsv').read_text().splitlines():
            cells = line.split('\t')
            rulers = cells[1].split('|')
            key = cells[3] and year not in found[cells[3]] and (researched(cells[3], year, True) or flag(cells[3], year, codes, rulers[1] if len(rulers) > 1 else '') or researched(cells[3], year))
            if key:
                found[cells[3]][year] = key
    keys, out = {row[0] for row in listed} | {'none'}, []
    for name, known in sorted(found.items()):
        spans = []
        for year in years:
            key = known.get(year)
            if spans and spans[-1][2] == key:
                spans[-1][1] = year
            else:
                spans.append([year, year, key])
        out += [f'{name}\t{a}\t{b}\t{key}\n' for a, b, key in spans if key]
        assert all(key in keys for _, _, key in spans if key), (name, spans)
    (OUT / 'rules.tsv').write_text(''.join(out))
    print(len(listed), 'flags,', len(out), 'rules,', sum(f.stat().st_size for f in OUT.iterdir()) // 1024, 'KB')


if __name__ == '__main__':
    main(*sys.argv[1:3])

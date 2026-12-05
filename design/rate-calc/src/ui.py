# -*- coding: utf-8 -*-
"""Общие части макетов «Калькулятора темпа»: стили Slate, значки, окно, строки дерева, панели.

Размеры в пикселях макета 1280x800: при GUI Scale 2 одна единица GUI это два пикселя макета.
Цвета взяты из design/themes/slate.json, шрифт Inter из ядра (тот же, что в игре).
"""
import math

FONTS = 'file:///C:/Projects/RepYS/mods/RYSCore/common/src/main/resources/assets/ryscore/fonts'

CSS = """
@font-face{font-family:Inter;font-weight:400;src:url(%(f)s/inter_latin_400.ttf);unicode-range:U+0000-024F,U+2000-206F}
@font-face{font-family:Inter;font-weight:500;src:url(%(f)s/inter_latin_500.ttf);unicode-range:U+0000-024F,U+2000-206F}
@font-face{font-family:Inter;font-weight:600;src:url(%(f)s/inter_latin_600.ttf);unicode-range:U+0000-024F,U+2000-206F}
@font-face{font-family:Inter;font-weight:400;src:url(%(f)s/inter_cyrillic_400.ttf);unicode-range:U+0400-04FF}
@font-face{font-family:Inter;font-weight:500;src:url(%(f)s/inter_cyrillic_500.ttf);unicode-range:U+0400-04FF}
@font-face{font-family:Inter;font-weight:600;src:url(%(f)s/inter_cyrillic_600.ttf);unicode-range:U+0400-04FF}
@font-face{font-family:'Space Grotesk';font-weight:600;src:url(%(f)s/spacegrotesk_latin_600.ttf)}
:root{--panel:#1c1f27;--pb:#2c313d;--side:#16181f;--card:#20242e;--cb:#343a48;--slot:#12141a;--sb:#262a35;--hover:#2a2f3b;
--input:#0f1116;--btn:#272c38;--hi:#f7f8fb;--body:#e6e8ee;--mut:#8b93a5;--dim:#5f6678;--acc:#e4b23c;--acct:#15181f;
--ok:#6fcf8f;--warn:#e4b23c;--bad:#e36b6b;--modbg:#1f2a44;--modfg:#8fb4ff;--fnbg:#2a1f44;--fnfg:#c7a6ff;--tagbg:#1f3a2a;--tagfg:#8fe0a8}
*{box-sizing:border-box}
body{margin:0;width:1280px;height:800px;overflow:hidden;font-family:Inter,'Segoe UI',sans-serif;color:var(--body);font-size:12.5px;
background:linear-gradient(180deg,#5d7fa8 0%%,#3d5a7c 32%%,#4d6b3f 60%%,#2f3f2a 100%%)}
.dimmer{position:absolute;inset:0;background:rgba(14,16,22,.55)}
.win{position:absolute;background:var(--panel);border:1px solid var(--pb);border-radius:14px;box-shadow:0 24px 60px rgba(0,0,0,.45);overflow:hidden;display:flex;flex-direction:column}
.head{height:88px;flex:none;display:flex;align-items:center;padding:0 18px;gap:12px;border-bottom:1px solid var(--pb)}
.head .tt{font-family:'Space Grotesk',Inter,sans-serif;font-weight:600;font-size:20px;color:var(--hi);line-height:24px}
.head .st{font-size:12px;color:var(--mut);line-height:16px}
.sp{flex:1}
.slot{flex:none;background:var(--slot);border:1px solid var(--sb);border-radius:6px;display:flex;align-items:center;justify-content:center}
.btn{height:28px;padding:0 11px;border-radius:9px;background:var(--btn);border:1px solid var(--cb);color:var(--body);font-size:12px;font-weight:500;display:inline-flex;align-items:center;gap:6px;white-space:nowrap}
.btn.sq{width:28px;padding:0;justify-content:center}
.btn.pri{background:var(--acc);border-color:var(--acc);color:var(--acct);font-weight:600}
.btn.ghost{background:transparent;border-color:transparent;color:var(--mut)}
.btn.off{color:var(--dim)}
.field{height:28px;border-radius:8px;background:var(--input);border:1px solid var(--cb);display:inline-flex;align-items:center;padding:0 10px;color:var(--hi);font-weight:600;font-size:13px}
.field.focus{border-color:var(--acc)}
.chip{height:20px;padding:0 7px;border-radius:6px;font-size:10.5px;font-weight:500;display:inline-flex;align-items:center;gap:4px;white-space:nowrap}
.chip.mod{background:var(--modbg);color:var(--modfg)}
.chip.fn{background:var(--fnbg);color:var(--fnfg)}
.chip.tag{background:var(--tagbg);color:var(--tagfg)}
.chip.mute{background:#232732;color:var(--mut)}
.chip.warn{background:#3a2f17;color:var(--warn)}
.chip.bad{background:#3a1f22;color:var(--bad)}
.tier{min-width:20px;height:18px;padding:0 5px;border-radius:5px;background:var(--btn);border:1px solid var(--cb);font-size:10.5px;font-weight:600;color:var(--hi);display:inline-flex;align-items:center;justify-content:center}
.bar{height:34px;flex:none;display:flex;align-items:center;padding:0 14px 0 16px;gap:8px;border-bottom:1px solid var(--pb)}
.tabs{display:flex;gap:18px;height:34px;align-items:stretch}
.tab{display:flex;align-items:center;gap:6px;font-size:12.5px;color:var(--mut);font-weight:500;border-bottom:2px solid transparent;margin-bottom:-1px}
.tab.on{color:var(--hi);border-bottom-color:var(--acc)}
.tab .n{font-size:10.5px;color:var(--dim)}
.seg{display:inline-flex;height:24px;border-radius:8px;background:var(--input);border:1px solid var(--cb);padding:2px;gap:2px}
.seg span{padding:0 9px;border-radius:6px;font-size:11.5px;color:var(--mut);display:flex;align-items:center;font-weight:500}
.seg span.on{background:#343a48;color:var(--hi)}
.seg span.lock{color:var(--dim)}
.lbl{font-size:10.5px;color:var(--dim);text-transform:uppercase;letter-spacing:.5px}
.body{flex:1;display:flex;min-height:0}
.main{flex:1;min-width:0;display:flex;flex-direction:column}
.side{width:300px;flex:none;background:var(--side);border-left:1px solid var(--pb);display:flex;flex-direction:column}
.cols{height:28px;flex:none;display:flex;align-items:center;padding:0 14px 0 16px}
.rows{flex:1;padding:0 8px;overflow:hidden}
.row{height:40px;display:flex;align-items:center;padding:0 6px 0 8px;border-radius:8px;position:relative}
.row.sel{background:var(--card);box-shadow:inset 0 0 0 1px var(--cb)}
.row.sel:before{content:'';position:absolute;left:-1px;top:8px;bottom:8px;width:3px;border-radius:2px;background:var(--acc)}
.row.hov{background:#1f232c}
.row .nm{font-size:12.5px;color:var(--hi);line-height:15px;white-space:nowrap}
.row .sb{font-size:10.5px;color:var(--dim);line-height:13px;white-space:nowrap}
.row.raw .nm{color:var(--body)}
.c-rate{width:128px;text-align:right;white-space:nowrap}
.c-mach{width:236px;padding-left:20px;display:flex;align-items:center;gap:6px;white-space:nowrap}
.c-num{width:74px;text-align:right;white-space:nowrap}
.c-load{width:92px;display:flex;align-items:center;gap:7px;justify-content:flex-end;white-space:nowrap}
.num{font-weight:600;color:var(--hi);font-size:13px}
.unit{color:var(--mut);font-size:11px}
.exact{color:var(--dim);font-size:10.5px}
.track{width:44px;height:4px;border-radius:2px;background:var(--slot);overflow:hidden}
.track i{display:block;height:100%%;background:var(--ok);border-radius:2px}
.guide{width:22px;height:40px;flex:none;position:relative}
.guide.v:before{content:'';position:absolute;left:10px;top:0;bottom:0;width:1px;background:var(--pb)}
.guide.t:before{content:'';position:absolute;left:10px;top:0;bottom:0;width:1px;background:var(--pb)}
.guide.t:after,.guide.l:after{content:'';position:absolute;left:10px;top:20px;width:9px;height:1px;background:var(--pb)}
.guide.l:before{content:'';position:absolute;left:10px;top:0;height:20px;width:1px;background:var(--pb)}
.sec{padding:12px 14px 4px}
.sec h4{margin:0 0 8px;font-size:10.5px;font-weight:500;color:var(--dim);text-transform:uppercase;letter-spacing:.5px;display:flex;align-items:center;gap:6px}
.kv{display:flex;align-items:center;height:26px;gap:8px;font-size:12px}
.kv .k{color:var(--body);flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.kv .v{color:var(--hi);font-weight:600;white-space:nowrap}
.kv .v small{color:var(--mut);font-weight:400;font-size:11px}
.big{display:flex;gap:8px;padding:12px 14px 2px}
.big .b{flex:1;background:var(--card);border:1px solid var(--cb);border-radius:10px;padding:8px 10px}
.big .b .n{font-family:'Space Grotesk',Inter,sans-serif;font-weight:600;font-size:20px;color:var(--hi);line-height:24px;white-space:nowrap}
.big .b .n small{font-family:Inter,sans-serif;font-size:11px;color:var(--mut);font-weight:400}
.big .b .l{font-size:10.5px;color:var(--mut);line-height:14px}
.note{font-size:11px;color:var(--mut);line-height:15px}
.hr{height:1px;background:var(--pb);margin:8px 14px 0}
.foot{margin-top:auto;padding:12px 14px;display:flex;gap:8px;border-top:1px solid var(--pb)}
.card{background:var(--card);border:1px solid var(--cb);border-radius:10px}
.pop{position:absolute;background:var(--panel);border:1px solid var(--cb);border-radius:12px;box-shadow:0 18px 44px rgba(0,0,0,.55)}
.sw{width:36px;height:20px;border-radius:10px;background:var(--btn);border:1px solid var(--cb);position:relative;flex:none}
.sw i{position:absolute;top:3px;left:3px;width:12px;height:12px;border-radius:6px;background:var(--mut)}
.sw.on{background:#3d3212;border-color:var(--acc)}
.sw.on i{left:19px;background:var(--acc)}
.callout{position:absolute;font-size:11.5px;color:#fff;background:rgba(14,16,22,.82);border:1px solid rgba(255,255,255,.18);border-radius:8px;padding:6px 9px;line-height:15px}
.delta{font-size:10.5px;font-weight:500}
.delta.ok{color:var(--ok)}
.delta.bad{color:var(--bad)}
.mono{font-family:Consolas,monospace;font-size:11px;color:var(--body);line-height:16px;white-space:pre}
""" % {'f': FONTS}

# ---- значки ----

ITEMS = {
    'packet': ('#8fd6ff', '#2f6fd0', 'sq'), 'board': ('#62d0a0', '#23775a', 'sq'), 'etched': ('#e0bc62', '#8a6520', 'sq'),
    'exposed': ('#cfa8ff', '#6a48bd', 'sq'), 'blank': ('#a7b0c2', '#596273', 'sq'), 'bile': ('#c2e054', '#66891a', 'fl'),
    'siplate': ('#b4bed2', '#4c576d', 'sq'), 'silicon': ('#7b869c', '#363d4e', 'sq'), 'coil': ('#ffa574', '#bb4d27', 'sq'),
    'wire': ('#ffd363', '#c4861a', 'sq'), 'noise': ('#eef1f8', '#8891a3', 'fl'), 'capsule': ('#7ff2e2', '#1c998d', 'sq'),
    'hot': ('#ff8454', '#bd3318', 'fl'), 'cold': ('#74bfff', '#2a6bca', 'fl'), 'coke': ('#5a606e', '#22252d', 'sq'),
    'ash': ('#c2bbaf', '#787267', 'sq'), 'coal': ('#3d414c', '#14161b', 'sq'), 'water': ('#5595ff', '#234dba', 'fl'),
    'su': ('#f0c659', '#a87a14', 'pw'), 'fe': ('#f08080', '#a83a3a', 'pw'), 'slag': ('#9a7f5f', '#5a442c', 'fl'),
    'piston': ('#c9a66b', '#7a5a2c', 'sq'), 'iron': ('#d8dce4', '#8a909c', 'sq'), 'brass': ('#e9c46a', '#a3791f', 'sq'),
}
MACHINES = {
    'perforator': '#4b8fe6', 'seq': '#c08a4e', 'etch': '#b9da4f', 'uv': '#c9a0ff', 'slicer': '#8fb4ff', 'press': '#ff9d6b',
    'heat': '#ff7a4a', 'cokeoven': '#9a7558', 'mixer': '#c08a4e', 'chamber': '#a7b0c2', 'mana': '#7ff2e2', 'bench': '#b08d57',
}


def ico(key, size=32):
    """Значок предмета, жидкости или вида мощности: цветная плашка, как в макетах семьи."""
    a, b, kind = ITEMS[key]
    r = {'sq': size * 0.22, 'fl': size * 0.5, 'pw': size * 0.22}[kind]
    inner = ''
    if kind == 'pw':
        inner = '<div style="width:%dpx;height:%dpx;border-radius:50%%;border:2px solid rgba(255,255,255,.85)"></div>' % (size * 0.44, size * 0.44)
    if kind == 'fl':
        inner = '<div style="width:%dpx;height:%dpx;border-radius:50%%;background:rgba(255,255,255,.35);margin:-%dpx 0 0 -%dpx"></div>' % (size * 0.28, size * 0.28, size * 0.2, size * 0.2)
    return ('<div style="width:%dpx;height:%dpx;flex:none;border-radius:%.1fpx;background:linear-gradient(135deg,%s,%s);display:flex;align-items:center;'
            'justify-content:center;box-shadow:inset 0 0 0 1px rgba(0,0,0,.25)">%s</div>') % (size, size, r, a, b, inner)


def mico(key, size=16):
    """Значок машины: тёмный корпус с цветным ядром."""
    c = MACHINES[key]
    return ('<div style="width:%dpx;height:%dpx;flex:none;border-radius:%.1fpx;background:#3a404d;box-shadow:inset 0 0 0 1px #596070;display:flex;'
            'align-items:center;justify-content:center"><div style="width:%dpx;height:%dpx;border-radius:2px;background:%s"></div></div>') % (
        size, size, size * 0.2, size * 0.44, size * 0.44, c)


def slot(inner, size=28):
    return '<div class="slot" style="width:%dpx;height:%dpx">%s</div>' % (size, size, inner)


def svg(name, size=12, color='currentColor'):
    p = {
        'down': '<path d="M3 4.5 6 7.5 9 4.5" fill="none" stroke="%s" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>',
        'right': '<path d="M4.5 3 7.5 6 4.5 9" fill="none" stroke="%s" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>',
        'minus': '<path d="M3 6h6" stroke="%s" stroke-width="1.6" stroke-linecap="round"/>',
        'plus': '<path d="M3 6h6M6 3v6" stroke="%s" stroke-width="1.6" stroke-linecap="round"/>',
        'x': '<path d="M3 3l6 6M9 3l-6 6" stroke="%s" stroke-width="1.5" stroke-linecap="round"/>',
        'loop': '<path d="M9.5 6a3.5 3.5 0 1 1-1.2-2.6M9.6 1.8v2.4H7.2" fill="none" stroke="%s" stroke-width="1.3" stroke-linecap="round" stroke-linejoin="round"/>',
        'lock': '<rect x="2.8" y="5.4" width="6.4" height="4.6" rx="1" fill="%s"/><path d="M4.2 5.4V4a1.8 1.8 0 0 1 3.6 0v1.4" fill="none" stroke="%s" stroke-width="1.2"/>',
        'pen': '<path d="M2.5 9.5l.5-2 5-5 1.5 1.5-5 5z" fill="none" stroke="%s" stroke-width="1.2" stroke-linejoin="round"/>',
        'warn': '<path d="M6 1.8 11 10.2H1z" fill="none" stroke="%s" stroke-width="1.2" stroke-linejoin="round"/><path d="M6 5v2.4M6 8.6v.2" stroke="%s" stroke-width="1.2" stroke-linecap="round"/>',
        'pin': '<path d="M6 1.5a2.8 2.8 0 0 1 2.8 2.8C8.8 6.6 6 10.5 6 10.5S3.2 6.6 3.2 4.3A2.8 2.8 0 0 1 6 1.5z" fill="none" stroke="%s" stroke-width="1.2"/>',
        'doc': '<path d="M3 1.5h4l2 2v7H3z" fill="none" stroke="%s" stroke-width="1.2" stroke-linejoin="round"/><path d="M4.6 6h2.8M4.6 8h2.8" stroke="%s" stroke-width="1"/>',
        'swap': '<path d="M2 4h7M7 2l2 2-2 2M10 8H3M5 6 3 8l2 2" fill="none" stroke="%s" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/>',
        'info': '<circle cx="6" cy="6" r="4.4" fill="none" stroke="%s" stroke-width="1.2"/><path d="M6 5.4v3M6 3.6v.2" stroke="%s" stroke-width="1.2" stroke-linecap="round"/>',
        'check': '<path d="M2.5 6.2 5 8.6 9.5 3.6" fill="none" stroke="%s" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>',
        'search': '<circle cx="5.2" cy="5.2" r="3.2" fill="none" stroke="%s" stroke-width="1.3"/><path d="M7.6 7.6 10.2 10.2" stroke="%s" stroke-width="1.3" stroke-linecap="round"/>',
        'gauge': '<path d="M1.8 8.6a4.4 4.4 0 1 1 8.4 0" fill="none" stroke="%s" stroke-width="1.3" stroke-linecap="round"/><path d="M6 7.6 8 4.6" stroke="%s" stroke-width="1.3" stroke-linecap="round"/>',
    }[name]
    return '<svg width="%d" height="%d" viewBox="0 0 12 12" style="flex:none">%s</svg>' % (size, size, p.replace('%s', color))


# ---- числа ----

def num(v, digits=2):
    """Число по-русски: тонкий пробел в тысячах, запятая в дробях, без лишних нулей."""
    if abs(v - round(v)) < 1e-9:
        s = '{:,}'.format(int(round(v))).replace(',', '\u2009')
        return s
    s = ('{:,.%df}' % digits).format(v).rstrip('0').rstrip('.')
    return s.replace(',', '\u2009').replace('.', ',')


def machines(rate, per):
    """Сколько машин нужно: точно, целых, загрузка. Тот же счёт, что в gen/flows."""
    exact = rate / per
    n = max(1, int(math.ceil(exact - 1e-9)))
    return exact, n, exact / n


# ---- окно ----

def page(title, inner, extra_css=''):
    return ('<!doctype html><html lang="ru"><head><meta charset="utf-8"><title>%s</title><style>%s%s</style></head>'
            '<body><div class="dimmer"></div>%s</body></html>') % (title, CSS, extra_css, inner)


def rate_control(value, unit='в минуту', focus=False):
    return ('<div class="btn sq">%s</div><div class="field%s" style="width:76px;justify-content:flex-end">%s</div>'
            '<div class="btn" style="padding:0 8px 0 10px">%s %s</div><div class="btn sq">%s</div>') % (
        svg('minus'), ' focus' if focus else '', value, unit, svg('down', 11, '#8b93a5'), svg('plus'))


def header(icon, title, value, unit='в минуту', presets=None, sub='Калькулятор темпа', focus=False):
    chips = ''
    if presets:
        chips = '<span class="lbl" style="margin-right:2px">Цели сборки</span>'
        for name, on in presets:
            chips += '<div class="btn%s" style="height:26px;border-radius:8px;%s">%s</div>' % (
                '' if on else ' ghost', 'background:#343a48;color:#f7f8fb' if on else 'border-color:#343a48', name)
        chips += '<div style="width:1px;height:24px;background:#2c313d;margin:0 6px"></div>'
    return ('<div class="head">%s<div><div class="tt">%s</div><div class="st">%s</div></div><div class="sp"></div>%s%s'
            '<div style="width:6px"></div><div class="btn sq ghost">%s</div></div>') % (
        slot(icon, 44), title, sub, chips, rate_control(value, unit, focus), svg('x', 13, '#8b93a5'))


def toolbar(tabs, active, tier='I', boost=False, mods=False, mixed=False, tiers=('I', 'II', 'III'), locked=()):
    t = '<div class="tabs">'
    for i, (name, n) in enumerate(tabs):
        t += '<div class="tab%s">%s%s</div>' % (' on' if i == active else '', name, '<span class="n">%s</span>' % n if n != '' else '')
    t += '</div><div class="sp"></div>'
    seg = '<span class="lbl">Ступень</span><div class="seg">'
    for s in tiers:
        cls = ' on' if s == tier and not mixed else (' lock' if s in locked else '')
        seg += '<span class="%s">%s%s</span>' % (cls.strip(), svg('lock', 10, '#5f6678') + '&nbsp;' if s in locked else '', s)
    if mixed:
        seg += '<span class="on">разные</span>'
    seg += '</div>'
    sw = lambda on: '<div class="sw%s"><i></i></div>' % (' on' if on else '')
    seg += '<div style="width:8px"></div><span class="lbl">Присадки</span>' + sw(boost)
    seg += '<div style="width:8px"></div><span class="lbl">Модули</span>' + sw(mods)
    return '<div class="bar">%s%s</div>' % (t, seg)


def colhead():
    c = lambda text, cls, st='': '<div class="lbl %s" style="%s">%s</div>' % (cls, st, text)
    return ('<div class="cols"><div class="lbl" style="flex:1;padding-left:6px">Что и чем делается</div>%s%s%s%s</div>') % (
        c('Темп', 'c-rate'), c('Машина', 'c-mach', 'display:block'), c('Машин', 'c-num'), c('Загрузка', 'c-load', 'display:block;text-align:right'))


def tree_row(n, guides, cls=''):
    """Строка дерева. n: словарь узла, guides: список видов линий слева ('', 'v', 't', 'l')."""
    g = ''.join('<div class="guide %s"></div>' % k for k in guides)
    kind = n.get('kind', 'machine')
    chev = '<div style="width:16px;flex:none;display:flex;justify-content:center">%s</div>' % (
        svg('down', 11, '#8b93a5') if n.get('children') else ('' if kind != 'closed' else svg('right', 11, '#8b93a5')))
    name = '<div style="margin-left:8px;min-width:0"><div class="nm">%s</div>%s</div>' % (
        n['name'], '<div class="sb">%s</div>' % n['sub'] if n.get('sub') else '')
    tags = ''
    for t in n.get('tags', []):
        tags += '<div class="chip %s" style="margin-left:8px">%s</div>' % (t[0], t[1])
    rate = '<div class="c-rate"><span class="num">%s</span> <span class="unit">%s</span></div>' % (n['rate'], n.get('unit', '/мин'))
    if kind == 'machine' or kind == 'manual':
        badge = '<span class="tier">%s</span>' % n['tier'] if n.get('tier') else ''
        marks = ''
        if n.get('boost'):
            marks += '<span class="chip fn">%s</span>' % n['boost']
        if n.get('mods'):
            marks += '<span class="chip mod">%s</span>' % n['mods']
        if kind == 'manual':
            marks += '<span class="chip %s">%s%s</span>' % (n.get('mcls', 'mute'), svg('pen', 10), n['manual'])
        mach = '<div class="c-mach">%s<span style="font-size:11.5px;color:#e6e8ee;overflow:hidden;text-overflow:ellipsis">%s</span>%s%s</div>' % (
            mico(n['mkey'], 16), n['machine'], badge, marks)
        if n.get('count') is None:
            cnt = '<div class="c-num"><span class="exact">нет данных</span></div><div class="c-load"></div>'
        else:
            exact, c, load = n['count']
            ex = '' if abs(exact - c) < 1e-9 else '<span class="exact">%s</span>&nbsp;&nbsp;' % num(exact)
            col = '#6fcf8f' if load <= 1.0001 else '#e36b6b'
            cnt = ('<div class="c-num">%s<span class="num" style="font-size:14px">%d</span></div>'
                   '<div class="c-load"><div class="track"><i style="width:%d%%;background:%s"></i></div><span style="font-size:11.5px;color:#8b93a5;width:32px;text-align:right">%d%%</span></div>') % (
                ex, c, min(100, round(load * 100)), col, round(load * 100))
    else:
        mach = '<div class="c-mach"></div>'
        cnt = '<div class="c-num"></div><div class="c-load"></div>'
    return '<div class="row %s %s">%s%s%s%s%s<div class="sp"></div>%s%s%s</div>' % (
        'raw' if kind in ('raw', 'ready', 'loop') else '', cls, g, chev, slot(n['icon'], 36), name, tags, rate, mach, cnt)


def flatten(node, guides=None, out=None, sel=None):
    """Дерево в строки с линиями-направляющими."""
    out = [] if out is None else out
    guides = [] if guides is None else guides
    out.append(tree_row(node, guides, 'sel' if sel and node.get('id') == sel else node.get('cls', '')))
    kids = node.get('children', [])
    base = [('v' if g in ('t', 'v') else '') for g in guides]
    for i, k in enumerate(kids):
        flatten(k, base + ['l' if i == len(kids) - 1 else 't'], out, sel)
    return out


def kv(icon, k, v, small=''):
    return '<div class="kv">%s<div class="k">%s</div><div class="v">%s%s</div></div>' % (icon, k, v, ' <small>%s</small>' % small if small else '')


def bigs(items):
    return '<div class="big">%s</div>' % ''.join(
        '<div class="b"><div class="n">%s%s</div><div class="l">%s</div></div>' % (n, ' <small>%s</small>' % u if u else '', l) for n, u, l in items)

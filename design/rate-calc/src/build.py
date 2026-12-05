# -*- coding: utf-8 -*-
"""Собирает HTML макетов «Калькулятора темпа» RYSIndex (задача 8.7). Снимки делает shoot.ps1.

Числа линии «Пакет помех» условные (линии слоя 5 в gen/flows ещё нет), счёт машин настоящий: ui.machines.
Числа линии «Каркас: жар» взяты из reports/flows.md сборки «Двигатель Разрушения».
"""
import os
from ui import *  # noqa: F401,F403
import ui

HERE = os.path.dirname(os.path.abspath(__file__))
WIN = 'left:40px;top:24px;width:1200px;height:752px'
PRESETS = [('Удержание 6', True), ('Пролом 15', False)]
TABS = [('Дерево', ''), ('Машины', '6'), ('Отчёт', '')]


def write(name, html):
    with open(os.path.join(HERE, name + '.html'), 'w', encoding='utf-8') as f:
        f.write(html)
    print(name)


# ---- линия «Пакет помех» ----

def packet_tree(rate=6.0, tier='I', boost=False, mods=0, etch='bile', sel=None):
    """Дерево пакета помех. tier, boost, mods относятся к Перфоратору (машина RYSMachines), etch: рецепт травления."""
    mult = {'I': 1, 'II': 3, 'III': 9}[tier] * (2 if boost else 1) * (1.25 ** mods)
    perf = machines(rate, 0.8 * mult)
    seq = machines(rate, 4.0)
    uv = machines(rate, 1.5)
    slicer = machines(rate, 3.0)
    press = machines(rate, 2.4)
    etched = {
        'id': 'etched', 'name': 'Травленая плата', 'icon': ico('etched'), 'rate': num(rate),
        'children': [
            {'id': 'exposed', 'name': 'Засвеченная плата', 'sub': 'УФ-засветка', 'icon': ico('exposed'), 'rate': num(rate), 'machine': 'УФ-камера', 'mkey': 'uv',
             'count': uv, 'children': [
                 {'id': 'blank', 'kind': 'ready', 'name': 'Пустая плата', 'icon': ico('blank'), 'rate': num(rate), 'tags': [('mute', 'беру готовым')]}]},
        ]}
    if etch == 'bile':
        etched.update(sub='Травление Желчью', machine='Травильный бак', mkey='etch', count=machines(rate, 1.6))
        etched['children'].append({'id': 'bile', 'kind': 'raw', 'name': 'Желчь', 'icon': ico('bile'), 'rate': num(rate * 150), 'unit': 'мБ/мин', 'tags': [('mute', 'снаружи')]})
    else:
        etched.update(sub='Травление кислотой', machine='Травильный бак', mkey='etch', count=machines(rate, 0.4))
        etched['children'].append({'id': 'acid', 'kind': 'raw', 'name': 'Травильная кислота', 'icon': ico('slag'), 'rate': num(rate * 250), 'unit': 'мБ/мин', 'tags': [('mute', 'снаружи')]})
    kids = [
        {'id': 'board', 'kind': 'manual', 'name': 'Плата помех', 'sub': 'Последовательная сборка', 'icon': ico('board'), 'rate': num(rate), 'machine': 'Линия сборки',
         'mkey': 'seq', 'manual': '4 /мин', 'count': seq, 'children': [
             etched,
             {'id': 'siplate', 'name': 'Кремниевая пластина', 'sub': 'Нарезка', 'icon': ico('siplate'), 'rate': num(rate), 'machine': 'Слайсер', 'mkey': 'slicer', 'count': slicer,
              'children': [{'id': 'silicon', 'kind': 'raw', 'name': 'Кремний', 'icon': ico('silicon'), 'rate': num(rate), 'tags': [('mute', 'снаружи')]}]},
             {'id': 'coil', 'name': 'Катушка помех', 'sub': 'Намотка', 'icon': ico('coil'), 'rate': num(rate), 'machine': 'Металлический пресс', 'mkey': 'press', 'count': press,
              'children': [{'id': 'wire', 'kind': 'raw', 'name': 'Живой провод', 'icon': ico('wire'), 'rate': num(rate * 2), 'tags': [('mute', 'снаружи')]}]},
         ]},
        {'id': 'noise', 'kind': 'raw', 'name': 'Белый шум', 'icon': ico('noise'), 'rate': num(rate * 200), 'unit': 'мБ/мин', 'tags': [('mute', 'снаружи')]},
    ]
    if boost:
        kids.append({'id': 'capsule', 'kind': 'raw', 'name': 'Зарядная капсула', 'icon': ico('capsule'), 'rate': num(perf[0] * 0.5), 'tags': [('fn', 'присадка'), ('mute', 'снаружи')]})
    root = {'id': 'packet', 'name': 'Пакет помех', 'sub': 'Запись шума', 'icon': ico('packet'), 'rate': num(rate), 'machine': 'Перфоратор', 'mkey': 'perforator', 'tier': tier,
            'boost': 'присадка ×2' if boost else None, 'mods': ('модули ×%d' % mods) if mods else None, 'count': perf, 'children': kids}
    total = perf[1] + seq[1] + etched['count'][1] + uv[1] + slicer[1] + press[1]
    # энергия Перфоратора: 600 FE/т на машину ступени I, ступень II ×2, III ×4, модуль ×1,1; присадка энергию не трогает
    energy = perf[0] * 600 * {'I': 1, 'II': 2, 'III': 4}[tier] * (1.1 ** mods) + slicer[0] * 80 + press[0] * 120
    return root, {'machines': total, 'energy': energy, 'su': seq[0] * 512, 'perf': perf, 'etch': etched['count']}


def side_tabs(active):
    return ('<div style="padding:12px 14px 0;display:flex"><div class="seg" style="flex:1"><span class="%s" style="flex:1;justify-content:center">Итог</span>'
            '<span class="%s" style="flex:1;justify-content:center">Шаг</span></div></div>') % ('on' if active == 0 else '', 'on' if active == 1 else '')


def summary(t, rate=6.0, boost=False, etch='bile', delta=None, foot=True, compare=None):
    d = lambda k: '' if not delta or k not in delta else ' <span class="delta %s">%s</span>' % delta[k]
    s = side_tabs(0)
    if compare:
        s += ('<div style="margin:10px 14px 0;padding:7px 9px;border-radius:8px;background:#20242e;border:1px solid #343a48;display:flex;align-items:center;gap:7px">'
              '%s<div class="note" style="flex:1"><span style="color:#e6e8ee">Сравнение</span> с запомненным:<br>%s</div>%s</div>') % (
            svg('swap', 12, '#8b93a5'), compare, svg('x', 11, '#5f6678'))
    s += bigs([(num(t['machines']) + d('machines'), '', 'машин всего'), (num(round(t['energy'])) + d('energy'), 'FE/т', 'энергия')])
    s += '<div class="sec" style="padding-top:8px">%s</div>' % kv(ico('su', 16), 'Вращение', num(round(t['su'])), 'SU')
    s += '<div class="hr"></div><div class="sec"><h4>Снаружи, в минуту</h4>'
    if etch == 'bile':
        s += kv(ico('bile', 16), 'Желчь', num(rate * 150), 'мБ')
    else:
        s += kv(ico('slag', 16), 'Травильная кислота', num(rate * 250), 'мБ')
    s += kv(ico('noise', 16), 'Белый шум', num(rate * 200), 'мБ')
    s += kv(ico('wire', 16), 'Живой провод', num(rate * 2), 'шт')
    s += kv(ico('silicon', 16), 'Кремний', num(rate), 'шт')
    s += kv(ico('blank', 16), 'Пустая плата', num(rate), 'шт')
    if boost:
        s += kv(ico('capsule', 16), 'Зарядная капсула' + d('capsule'), num(t['perf'][0] * 0.5), 'шт')
    s += '</div><div class="hr"></div><div class="sec"><h4>Отходы</h4><div class="note">Отходов нет: всё, что выходит, уходит в дело.</div></div>'
    if foot:
        s += FOOT
    return s


FOOT = '<div class="foot"><div class="btn pri" style="flex:1;justify-content:center">%s Закрепить целью</div><div class="btn">%s Запомнить</div></div>' % (
    svg('pin', 12, '#15181f'), svg('swap', 12))


def window(head, bar, rows, side, extra='', cols=True, main=None):
    inner = main if main is not None else '%s<div class="rows">%s</div>' % (colhead() if cols else '', ''.join(rows))
    return ('<div class="win" style="%s">%s%s<div class="body"><div class="main">%s</div>'
            '<div class="side">%s</div></div></div>%s') % (WIN, head, bar, inner, side, extra)


def p01():
    root, t = packet_tree()
    write('01_tree', page('01 дерево', window(
        header(ico('packet', 32), 'Пакет помех', '6', presets=PRESETS), toolbar(TABS, 0), flatten(root), summary(t))))


# ---- 02: шаг ----

def stepper(v, hint):
    return ('<div class="btn sq" style="width:22px;height:22px;border-radius:7px">%s</div><div style="width:22px;text-align:center;font-weight:600;color:#f7f8fb">%s</div>'
            '<div class="btn sq" style="width:22px;height:22px;border-radius:7px">%s</div><span class="note" style="margin-left:6px">%s</span>') % (
        svg('minus', 10), v, svg('plus', 10), hint)


def inspector():
    s = side_tabs(1)
    s += ('<div class="sec" style="display:flex;align-items:center;gap:9px;padding-bottom:2px">%s<div><div style="font-weight:600;color:#f7f8fb;font-size:13px">Пакет помех</div>'
          '<div class="note">Перфоратор · запись шума</div></div></div>') % slot(ico('packet', 32), 36)
    # рецепт
    arrow = '<div style="color:#5f6678;font-size:14px;margin:0 2px">→</div>'
    cell = lambda i, t: '<div style="display:flex;flex-direction:column;align-items:center;gap:2px">%s<span style="font-size:10px;color:#8b93a5">%s</span></div>' % (slot(i, 26), t)
    s += ('<div class="sec"><h4>Рецепт<span class="sp"></span><span style="text-transform:none;letter-spacing:0">1 из 1</span></h4>'
          '<div class="card" style="padding:9px 10px;display:flex;align-items:flex-start;gap:7px">%s%s%s%s%s</div>'
          '<div class="note" style="margin-top:6px">На одну машину ступени I, в минуту.</div></div>') % (
        cell(ico('board', 16), '0,8'), cell(ico('noise', 16), '160 мБ'), cell(ico('fe', 16), '600/т'), arrow, cell(ico('packet', 16), '0,8'))
    # ступень
    s += ('<div class="sec"><h4>Ступень машины</h4><div class="seg" style="display:flex"><span style="flex:1;justify-content:center">I&nbsp;<small style="color:#5f6678">×1</small></span>'
          '<span class="on" style="flex:1;justify-content:center">II&nbsp;<small style="color:#8b93a5">×3</small></span>'
          '<span style="flex:1;justify-content:center">III&nbsp;<small style="color:#5f6678">×9</small></span></div>'
          '<div class="note" style="margin-top:6px">Ступень II: корпуса из Нервного волокна.</div></div>')
    # модули
    s += ('<div class="sec"><h4>Модули<span class="sp"></span><span style="text-transform:none;letter-spacing:0">потолок темпа ×18</span></h4>'
          '<div style="display:flex;align-items:center;gap:6px;height:28px">%s<div style="flex:1;min-width:0"><div style="font-size:12px;color:#e6e8ee">Усилитель записи</div></div>%s</div>'
          '<div class="note">Темп ×1,25, энергия ×1,1 за каждый.</div></div>') % (mico('mana', 16), stepper(1, 'до 2'))
    # присадка
    s += ('<div class="sec"><h4>Присадки</h4><div style="display:flex;align-items:center;gap:8px;height:28px">%s<div style="flex:1"><div style="font-size:12px;color:#e6e8ee">Зарядная капсула</div></div>'
          '<div class="sw"><i></i></div></div><div class="note">Темп ×2, уходит 0,5 шт/мин на машину. Капсулы тоже придётся делать.</div></div>') % ico('capsule', 16)
    # итог шага
    s += ('<div style="margin:12px 14px 0;padding:10px;border-radius:10px;background:#20242e;border:1px solid #343a48">'
          '<div class="kv" style="height:22px"><div class="k" style="color:#8b93a5">Одна машина</div><div class="v">3 <small>/мин</small></div></div>'
          '<div class="kv" style="height:22px"><div class="k" style="color:#8b93a5">Нужно на 6 /мин</div><div class="v">2 <small>машины</small></div></div>'
          '<div class="kv" style="height:22px"><div class="k" style="color:#8b93a5">Загрузка</div><div class="v">100%</div></div></div>')
    s += ('<div class="foot" style="align-items:center"><div style="flex:1"><div style="font-size:12px;color:#e6e8ee">Беру готовым</div>'
          '<div class="note">ветка ниже не считается</div></div><div class="sw"><i></i></div></div>')
    return s


def p02():
    root, t = packet_tree(tier='II', mods=1, sel='packet')
    write('02_step', page('02 шаг', window(
        header(ico('packet', 32), 'Пакет помех', '6', presets=PRESETS), toolbar(TABS, 0, mixed=True), flatten(root, sel='packet'), inspector())))


# ---- 03: выбор рецепта ----

def option(sel, icon, title, machine, per, count, needs, lock=None):
    mark = ('<div style="width:16px;height:16px;border-radius:8px;border:1.5px solid %s;display:flex;align-items:center;justify-content:center;flex:none">%s</div>') % (
        '#e4b23c' if sel else '#343a48', '<div style="width:8px;height:8px;border-radius:4px;background:#e4b23c"></div>' if sel else '')
    right = ('<div style="text-align:right;white-space:nowrap"><span class="num" style="font-size:14px">%s</span> <span class="unit">%s</span><div class="exact">%s</div></div>' % count
             if not lock else '<div class="chip bad">%s %s</div>' % (svg('lock', 10, '#e36b6b'), lock))
    return ('<div style="display:flex;align-items:center;gap:10px;padding:9px 10px;border-radius:9px;%s%s">%s%s<div style="flex:1;min-width:0">'
            '<div style="font-size:12.5px;color:#f7f8fb;font-weight:500">%s</div><div class="note">%s · %s</div><div class="note" style="color:#5f6678">%s</div></div>%s</div>') % (
        'background:#20242e;box-shadow:inset 0 0 0 1px #343a48;' if sel else '', 'opacity:.55;' if lock else '', mark, slot(icon, 28), title, machine, per, needs, right)


def p03():
    root, t = packet_tree(sel='etched')
    pop = ('<div class="pop" style="left:420px;top:300px;width:528px;padding:12px">'
           '<div style="display:flex;align-items:center;gap:8px;padding:0 2px 8px">%s<div style="font-weight:600;color:#f7f8fb;font-size:13px;white-space:nowrap">Чем делать травленую плату</div><div class="sp"></div>'
           '<div class="btn" style="height:24px;font-size:11px">Меньше машин</div><div class="btn" style="height:24px;font-size:11px">Меньше энергии</div></div>%s%s%s'
           '<div style="height:1px;background:#2c313d;margin:8px 0"></div>'
           '<div style="display:flex;align-items:center;gap:10px;padding:2px 10px"><div style="flex:1"><div style="font-size:12px;color:#e6e8ee">Беру готовым</div>'
           '<div class="note">Плата приходит с другой линии, ветка не считается.</div></div><div class="sw"><i></i></div></div>'
           '<div style="display:flex;align-items:center;gap:10px;padding:8px 10px 2px"><div style="flex:1"><div style="font-size:12px;color:#e6e8ee">Запомнить выбор для этого предмета</div>'
           '<div class="note">Тот же рецепт возьмут дерево крафта и быстрый крафт.</div></div><div class="sw on"><i></i></div></div></div>') % (
        ico('etched', 16),
        option(True, mico('etch', 16), 'Травление Желчью', 'Травильный бак', '1,6 /мин на машину', ('4', 'машины', 'точно 3,75'), 'Желчь 900 мБ/мин, Засвеченная плата 6 /мин'),
        option(False, mico('etch', 16), 'Травление кислотой', 'Травильный бак', '0,4 /мин на машину', ('15', 'машин', 'точно 15'), 'Травильная кислота 1 500 мБ/мин, Засвеченная плата 6 /мин'),
        option(False, mico('uv', 16), 'Лазерная гравировка', 'Гравёр', '6 /мин на машину', None, 'Чистая плата 6 /мин, энергия 2 000 FE/т', lock='стадия «Сад»'))
    write('03_recipe', page('03 выбор рецепта', window(
        header(ico('packet', 32), 'Пакет помех', '6', presets=PRESETS), toolbar(TABS, 0), flatten(root, sel='etched'), summary(t), pop)))


# ---- 04: сравнение вариантов ----

def p04():
    root, t = packet_tree(tier='II', boost=True)
    side = summary(t, boost=True, compare='ступень I, без присадок', delta={'machines': ('ok', '−6'), 'energy': ('ok', '−3 000'), 'capsule': ('bad', 'новое')})
    write('04_compare', page('04 сравнение', window(
        header(ico('packet', 32), 'Пакет помех', '6', presets=PRESETS), toolbar(TABS, 0, tier='II', boost=True), flatten(root), side)))


# ---- 05: список машин ----

def mrow(icon, name, setup, count, makes, power, size, build=False):
    return ('<div class="row" style="height:42px">%s<div style="margin-left:9px;width:210px"><div class="nm">%s</div><div class="sb">%s</div></div>'
            '<div style="width:150px;display:flex;gap:5px;align-items:center">%s</div>'
            '<div style="width:64px;text-align:right"><span class="num" style="font-size:15px">%s</span></div>'
            '<div style="width:150px;text-align:right;white-space:nowrap">%s</div><div style="width:110px;text-align:right;color:#8b93a5;font-size:11.5px">%s</div><div class="sp"></div>'
            '%s</div>') % (slot(icon, 28), name, makes, setup, count, power, size,
                           '<div class="btn" style="height:24px;font-size:11px">Постройка</div>' if build else '<div style="width:78px"></div>')


def p05():
    root, t = packet_tree()
    pw = lambda v, u: '<span class="num">%s</span> <span class="unit">%s</span>' % (v, u)
    head = ('<div class="cols"><div class="lbl" style="width:255px;padding-left:6px">Машина и что делает</div><div class="lbl" style="width:150px">Ступень и начинка</div>'
            '<div class="lbl" style="width:64px;text-align:right">Штук</div><div class="lbl" style="width:150px;text-align:right">Питание</div>'
            '<div class="lbl" style="width:110px;text-align:right">Место</div></div>')
    rows = [
        mrow(mico('perforator', 16), 'Перфоратор', '<span class="tier">I</span><span class="chip mute">без модулей</span>', 8, 'Пакет помех, 6 /мин', pw('4 500', 'FE/т'), '7×5×9', build=True),
        mrow(mico('seq', 16), 'Линия сборки', '<span class="chip mute">%s 4 /мин на линию</span>' % svg('pen', 10), 2, 'Плата помех, 6 /мин', pw('768', 'SU'), 'своя'),
        mrow(mico('etch', 16), 'Травильный бак', '', 4, 'Травленая плата, 6 /мин', '<span class="exact">нет данных</span>', '1×1×1'),
        mrow(mico('uv', 16), 'УФ-камера', '', 4, 'Засвеченная плата, 6 /мин', '<span class="exact">нет данных</span>', '1×1×1'),
        mrow(mico('slicer', 16), 'Слайсер', '', 2, 'Кремниевая пластина, 6 /мин', pw('160', 'FE/т'), '1×1×1'),
        mrow(mico('press', 16), 'Металлический пресс', '', 3, 'Катушка помех, 6 /мин', pw('300', 'FE/т'), '3×3×1', build=True),
    ]
    mats = ''.join('<div style="position:relative">%s<span style="position:absolute;right:4px;bottom:3px;font-size:10px;font-weight:600;color:#fff;text-shadow:0 1px 2px #000">%s</span></div>' % (
        slot(ico(k, 32), 36), n) for k, n in [('iron', '576'), ('brass', '128'), ('siplate', '64'), ('piston', '32'), ('wire', '96'), ('blank', '16')])
    foot = ('<div style="margin:auto 16px 14px;padding:12px;border-radius:10px;background:#20242e;border:1px solid #343a48;display:flex;align-items:center;gap:12px">'
            '<div><div style="font-size:12.5px;color:#f7f8fb;font-weight:500">Материалы на постройку</div><div class="note">8 Перфораторов ступени I и 3 Металлических пресса. У одноблочных машин постройки нет.</div></div>'
            '<div class="sp"></div><div style="display:flex;gap:4px">%s</div><div class="btn">%s В цели</div></div>') % (mats, svg('pin', 12))
    main = head + '<div class="rows" style="flex:none">%s</div>%s' % (''.join(rows), foot)
    write('05_machines', page('05 машины', window(
        header(ico('packet', 32), 'Пакет помех', '6', presets=PRESETS), toolbar(TABS, 1), None, summary(t), main=main)))


# ---- 06: контур и отходы (числа reports/flows.md: Каркас, удержание) ----

def karkas_tree():
    return {'id': 'hot', 'name': 'Раскалённый теплоноситель', 'sub': 'Жаровой контур на коксе', 'icon': ico('hot'), 'rate': '48 000', 'unit': 'мБ/мин', 'machine': 'Жаровой контур',
            'mkey': 'heat', 'tier': 'I', 'count': (8.0, 8, 1.0), 'children': [
                {'id': 'cold', 'name': 'Холодный теплоноситель', 'sub': 'Смешивание', 'icon': ico('cold'), 'rate': '48 000', 'unit': 'мБ/мин', 'machine': 'Механический миксер', 'mkey': 'mixer',
                 'count': (2.28, 3, 0.76), 'children': [
                     {'id': 'water', 'kind': 'raw', 'name': 'Вода', 'icon': ico('water'), 'rate': '48 000', 'unit': 'мБ/мин', 'tags': [('mute', 'снаружи')]},
                     {'id': 'ash', 'kind': 'loop', 'name': 'Зола', 'icon': ico('ash'), 'rate': '48', 'tags': [('tag', svg('loop', 10) + ' контур: даёт Жаровой контур')]}]},
                {'id': 'coke', 'name': 'Кокс', 'sub': 'Коксование', 'icon': ico('coke'), 'rate': '12', 'machine': 'Коксовая печь', 'mkey': 'cokeoven', 'count': (3.75, 4, 0.9375), 'children': [
                    {'id': 'coal', 'kind': 'raw', 'name': 'Уголь', 'icon': ico('coal'), 'rate': '12', 'tags': [('mute', 'снаружи')]}]},
                {'id': 'su', 'kind': 'raw', 'name': 'Вращение', 'icon': ico('su'), 'rate': '18 719', 'unit': 'SU', 'tags': [('mute', 'снаружи'), ('mute', 'от 32 об/мин')]},
            ]}


def karkas_side():
    s = side_tabs(0)
    s += bigs([('15', '', 'машин всего'), ('18 719', 'SU', 'вращение')])
    s += '<div class="hr" style="margin-top:12px"></div><div class="sec"><h4>Снаружи, в минуту</h4>'
    s += kv(ico('water', 16), 'Вода', '48 000', 'мБ') + kv(ico('coal', 16), 'Уголь', '12', 'шт')
    s += '</div><div class="hr"></div><div class="sec"><h4>Контуры</h4>'
    s += kv(ico('ash', 16), 'Зола', '48 <small>из</small> 48', 'шт')
    s += '<div class="note" style="display:flex;gap:6px;align-items:center;color:#6fcf8f">%s замкнут: вся зола уходит в миксеры</div>' % svg('check', 11, '#6fcf8f')
    s += '</div><div class="hr"></div><div class="sec"><h4>Отходы, в минуту</h4>'
    s += kv(ico('slag', 16), 'Креозот', '6 000', 'мБ')
    s += ('<div style="margin-top:4px;padding:8px 9px;border-radius:8px;background:#3a2f17;display:flex;gap:7px"><div style="margin-top:1px">%s</div>'
          '<div class="note" style="color:#e4b23c">Креозот некуда девать. Когда бак печи заполнится, она встанет.</div></div></div>') % svg('warn', 12, '#e4b23c')
    return s + FOOT


KPRESETS = [('Удержание 48 000', True), ('Пролом 120 000', False)]


def p06():
    write('06_loop', page('06 контур и отходы', window(
        header(ico('hot', 32), 'Раскалённый теплоноситель', '48 000', unit='мБ в минуту', presets=KPRESETS), toolbar([('Дерево', ''), ('Машины', '3'), ('Отчёт', '')], 0),
        flatten(karkas_tree()), karkas_side())))


# ---- 07: отчёт ----

def p07():
    th = lambda cells: '<tr>%s</tr>' % ''.join('<th style="text-align:%s;font-weight:500;color:#5f6678;font-size:10.5px;text-transform:uppercase;letter-spacing:.5px;padding:0 12px 6px 0">%s</th>' % c for c in cells)
    td = lambda cells: '<tr>%s</tr>' % ''.join('<td style="text-align:%s;padding:6px 12px 6px 0;border-top:1px solid #2c313d;color:%s;white-space:nowrap">%s</td>' % c for c in cells)
    table = '<table style="border-collapse:collapse;width:100%;font-size:12.5px">' + th([('left', 'Процесс'), ('left', 'Машина'), ('left', 'Ступень'), ('right', 'Машин'), ('right', 'Точно'), ('right', 'Даёт')])
    for r in [('Жаровой контур на коксе', 'Жаровой контур', 'I', '8', '8', '48 000 мБ/мин'), ('Кокс в коксовой печи', 'Коксовая печь', '', '4', '3,75', '12 шт/мин'),
              ('Холодный теплоноситель в миксере', 'Механический миксер', '', '3', '2,28', '48 000 мБ/мин')]:
        table += td([('left', '#f7f8fb', r[0]), ('left', '#e6e8ee', r[1]), ('left', '#e6e8ee', r[2]), ('right', '#f7f8fb', '<b style="font-weight:600">%s</b>' % r[3]),
                     ('right', '#8b93a5', r[4]), ('right', '#e6e8ee', r[5])])
    table += '</table>'
    lines = ''.join('<div style="display:flex;gap:8px;line-height:20px"><span style="color:#5f6678;width:86px;flex:none">%s</span><span style="color:#e6e8ee">%s</span></div>' % l for l in [
        ('Снаружи', 'Вращение 18 719 SU, Уголь 12 шт/мин, Вода 48 000 мБ/мин'), ('Контур', 'Зола: отход даёт 48 шт/мин, линия тратит 48 шт/мин'),
        ('Отходы', 'Креозот 6 000 мБ/мин'), ('Итого', 'машин 15, последняя ступень 8')])
    main = ('<div style="padding:16px 18px;display:flex;flex-direction:column;gap:14px;flex:1">'
            '<div style="display:flex;align-items:center;gap:8px"><div><div style="font-size:13px;color:#f7f8fb;font-weight:600">Раскалённый теплоноситель, 48 000 мБ/мин</div>'
            '<div class="note">Ступень I, без присадок и модулей. Тот же вид, что у отчёта сборки.</div></div><div class="sp"></div>'
            '<div class="btn">%s Скопировать</div><div class="btn">%s В файл</div></div>'
            '<div class="card" style="padding:14px 16px 8px">%s</div><div class="card" style="padding:10px 16px;font-size:12.5px">%s</div>'
            '<div class="note" style="display:flex;gap:6px;align-items:center">%s Файл ляжет в config/rysindex/reports: таблица для людей и JSON для сверки с моделью сборки.</div></div>') % (
        svg('doc', 12), svg('doc', 12), table, lines, svg('info', 12, '#8b93a5'))
    write('07_report', page('07 отчёт', window(
        header(ico('hot', 32), 'Раскалённый теплоноситель', '48 000', unit='мБ в минуту', presets=KPRESETS), toolbar([('Дерево', ''), ('Машины', '3'), ('Отчёт', '')], 2),
        None, karkas_side(), main=main)))



# ---- 08: состояния ----

def cap(x, y, text, w=None):
    return '<div class="callout" style="left:%dpx;top:%dpx;%s">%s</div>' % (x, y, 'width:%dpx' % w if w else 'white-space:nowrap', text)


def p08():
    grow = lambda icon, name, chips, mute='': ('<div class="row" style="height:40px;padding-left:0">%s<div style="margin-left:9px" class="nm">%s</div><div class="sp"></div>%s%s</div>') % (
        slot(icon, 28), name, '<span class="unit">%s</span>' % mute if mute else '',
        ''.join('<div class="btn" style="height:24px;font-size:11px;margin-left:6px">%s</div>' % c for c in chips))
    a = ('<div class="win" style="left:40px;top:48px;width:590px;height:326px"><div class="head" style="height:60px">%s<div><div class="tt">Калькулятор темпа</div>'
         '<div class="st">Что делаем и сколько в минуту</div></div><div class="sp"></div><div class="btn sq ghost">%s</div></div>'
         '<div style="padding:12px 16px 0"><div class="field" style="display:flex;width:100%%;font-weight:400;color:#5f6678;gap:8px">%s Найти предмет или жидкость</div>'
         '<div class="lbl" style="margin:12px 0 4px">Цели сборки</div>%s%s<div class="lbl" style="margin:8px 0 4px">Недавние</div>%s</div></div>') % (
        slot(svg('gauge', 20, '#8b93a5'), 36), svg('x', 13, '#8b93a5'), svg('search', 12, '#5f6678'),
        grow(ico('packet', 16), 'Пакет помех', ['Удержание 6 /мин', 'Пролом 15 /мин']),
        grow(ico('hot', 16), 'Раскалённый теплоноситель', ['Удержание 48 000 мБ/мин', 'Пролом 120 000']),
        grow(ico('board', 16), 'Плата помех', [], '4 /мин · ступень II, присадки'))
    spin = ('<div style="width:34px;height:34px;border-radius:50%;border:3px solid #2c313d;border-top-color:#8b93a5;border-right-color:#8b93a5;transform:rotate(30deg)"></div>')
    b = ('<div class="win" style="left:650px;top:48px;width:590px;height:326px">%s<div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px">'
         '%s<div style="font-size:13px;color:#f7f8fb;font-weight:500">Считаем дерево</div><div class="note">Разобрано 214 рецептов, уровень 4 из 6</div>'
         '<div class="track" style="width:180px"><i style="width:62%%;background:#8b93a5"></i></div></div></div>') % (
        header(ico('packet', 32), 'Пакет помех', '6').replace('class="head"', 'class="head" style="height:60px"').replace('width:44px;height:44px', 'width:36px;height:36px'), spin)
    # нижний фрагмент: рецепт без времени и закрытая ступень с потолком
    root, t = packet_tree(tier='II', mods=2)
    root['count'] = machines(6.0, 0.8 * 4)
    root['tags'] = [('warn', 'потолок ×4')]
    board = root['children'][0]
    board.update(manual='темп не задан', mcls='warn', count=None)
    rows = flatten(root, sel='board')[:5]
    lockseg = ('<div class="sec"><h4>Ступень машины</h4><div class="seg" style="display:flex"><span style="flex:1;justify-content:center">I&nbsp;<small style="color:#5f6678">×1</small></span>'
               '<span class="on" style="flex:1;justify-content:center">II&nbsp;<small style="color:#8b93a5">×3</small></span>'
               '<span class="lock" style="flex:1;justify-content:center">%s&nbsp;III&nbsp;<small>×9</small></span></div>'
               '<div class="note" style="margin-top:6px;display:flex;gap:6px;align-items:center">%s Ступень III откроется на стадии «Сад».</div></div>') % (
        svg('lock', 10, '#5f6678'), svg('lock', 11, '#8b93a5'))
    capbox = ('<div class="sec"><h4>Модули<span class="sp"></span><span style="text-transform:none;letter-spacing:0">потолок темпа ×4</span></h4>'
              '<div style="display:flex;align-items:center;gap:6px;height:28px">%s<div style="flex:1;font-size:12px;color:#e6e8ee">Усилитель записи</div>%s</div>'
              '<div style="margin-top:6px;padding:8px 9px;border-radius:8px;background:#3a2f17;display:flex;gap:7px"><div style="margin-top:1px">%s</div>'
              '<div class="note" style="color:#e4b23c">Набрано ×4,69, машина держит ×4. Второй модуль почти ничего не даёт.</div></div></div>') % (
        mico('mana', 16), stepper(2, 'до 2'), svg('warn', 12, '#e4b23c'))
    side = ('<div class="sec" style="display:flex;align-items:center;gap:9px;padding-bottom:2px">%s<div><div style="font-weight:600;color:#f7f8fb;font-size:13px">Пакет помех</div>'
            '<div class="note">Перфоратор · запись шума</div></div></div>') % slot(ico('packet', 32), 36) + lockseg + capbox
    c = ('<div class="win" style="left:40px;top:422px;width:1200px;height:334px">%s<div class="body"><div class="main">%s<div class="rows">%s</div></div>'
         '<div class="side">%s</div></div></div>') % (toolbar(TABS, 0, mixed=True, locked=('III',)), colhead(), ''.join(rows), side)
    pop = ('<div class="pop" style="left:330px;top:572px;width:400px;padding:12px 14px">'
           '<div style="display:flex;align-items:center;gap:8px">%s<div style="font-weight:600;color:#f7f8fb;font-size:13px">У рецепта нет времени</div></div>'
           '<div class="note" style="margin:6px 0 10px">Последовательная сборка идёт со скоростью вашей ленты. Сколько плат в минуту даёт одна линия?</div>'
           '<div style="display:flex;align-items:center;gap:8px"><div class="field focus" style="width:70px;justify-content:flex-end">4</div>'
           '<div class="btn" style="padding:0 8px 0 10px">в минуту %s</div><div class="sp"></div><div class="btn">Задать</div></div>'
           '<div class="note" style="margin-top:10px;display:flex;gap:6px">%s<span>Число запомнится для этого рецепта. Пока его нет, машины шага не считаются, сырьё считается.</span></div></div>') % (
        svg('warn', 13, '#e4b23c'), svg('down', 11, '#8b93a5'), svg('info', 12, '#8b93a5'))
    caps = (cap(40, 14, 'Открыт без предмета: поиск, цели сборки, недавние') + cap(650, 14, 'Окно открыто сразу, дерево считается порциями') +
            cap(40, 388, 'Рецепт без времени: темп задаёт игрок') + cap(946, 388, 'Закрытая ступень и потолок машины'))
    write('08_states', page('08 состояния', a + b + c + pop + caps))


# ---- 09: откуда открывается и что остаётся на экране ----

def p09():
    cell = lambda i, t: '<div style="display:flex;flex-direction:column;align-items:center;gap:2px">%s<span style="font-size:10px;color:#8b93a5">%s</span></div>' % (slot(i, 28), t)
    card = ('<div class="win" style="left:40px;top:56px;width:600px;height:246px"><div class="head">%s<div><div class="tt">Пакет помех</div><div class="st">Пролом · 1 рецепт</div></div>'
            '<div class="sp"></div><div class="btn">Дерево</div><div class="btn" style="box-shadow:0 0 0 2px rgba(143,180,255,.55)">%s Темп</div><div class="btn sq ghost">%s</div></div>'
            '<div class="bar"><div class="tabs"><div class="tab on">Рецепты<span class="n">1</span></div><div class="tab">Использования<span class="n">4</span></div><div class="tab">Справка</div></div></div>'
            '<div style="padding:14px 16px;display:flex;align-items:center;gap:10px">%s<div><div style="font-size:12.5px;color:#f7f8fb;font-weight:500">Перфоратор</div>'
            '<div class="note">запись шума · 0,8 /мин · 600 FE/т</div></div><div class="sp"></div>%s%s<div style="color:#5f6678;font-size:14px">→</div>%s</div></div>') % (
        slot(ico('packet', 32), 44), svg('gauge', 12), svg('x', 13, '#8b93a5'), slot(mico('perforator', 32), 36),
        cell(ico('board', 16), '1'), cell(ico('noise', 16), '200 мБ'), cell(ico('packet', 16), '1'))
    mi = lambda text, key='', on=False, icon='': ('<div style="height:28px;display:flex;align-items:center;gap:8px;padding:0 10px;border-radius:7px;font-size:12px;color:%s;%s">'
                                                    '<div style="width:14px;display:flex;justify-content:center">%s</div>%s<div class="sp"></div><span style="color:#5f6678;font-size:11px">%s</span></div>') % (
        '#f7f8fb' if on else '#e6e8ee', 'background:#2a2f3b' if on else '', icon, text, key)
    menu = ('<div class="pop" style="left:40px;top:366px;width:250px;padding:6px">%s%s%s<div style="height:1px;background:#2c313d;margin:5px 4px"></div>%s%s</div>') % (
        mi('Рецепты', 'R'), mi('Использования', 'U'), mi('В закладки', 'A'), mi('Посчитать темп', '', True, svg('gauge', 12, '#8fb4ff')), mi('Закрепить целью', '', False, svg('pin', 12, '#8b93a5')))
    book = ('<div class="win" style="left:320px;top:366px;width:320px;height:178px;padding:14px 16px"><div style="font-family:\'Space Grotesk\',Inter;font-weight:600;font-size:14px;color:#f7f8fb">Слой 5. Нервы</div>'
            '<div style="font-size:12px;line-height:18px;color:#e6e8ee;margin-top:8px">Чтобы удержать слой, Сердцу нужно шесть пакетов помех в минуту. Для пролома пятнадцать.</div>'
            '<div style="margin-top:10px;display:flex;flex-direction:column;gap:6px"><div style="display:flex;align-items:center;gap:6px;color:#8fb4ff;font-size:12px">%s Посчитать линию: удержание, 6 в минуту</div>'
            '<div style="display:flex;align-items:center;gap:6px;color:#8fb4ff;font-size:12px">%s Посчитать линию: пролом, 15 в минуту</div></div></div>') % (
        svg('gauge', 12, '#8fb4ff'), svg('gauge', 12, '#8fb4ff'))
    def brow(mk, name, tier, have, need):
        done = have >= need
        dot = ('<div style="width:12px;height:12px;border-radius:6px;background:%s;%s"></div>') % (
            '#6fcf8f' if done else ('linear-gradient(90deg,#e4b23c 50%,transparent 50%)' if have else 'transparent'),
            '' if done else 'box-shadow:inset 0 0 0 1.5px %s' % ('#e4b23c' if have else '#5f6678'))
        return ('<div style="height:26px;display:flex;align-items:center;gap:7px;font-size:12px">%s%s<span style="color:%s">%s</span>%s<div class="sp"></div>'
                '<span style="font-weight:600;color:%s">%d</span><span style="color:#8b93a5;font-size:11px">из %d</span></div>') % (
            dot, mico(mk, 16), '#8b93a5' if done else '#f7f8fb', name, '<span class="tier" style="height:16px">%s</span>' % tier if tier else '',
            '#6fcf8f' if done else '#f7f8fb', have, need)
    board = ('<div style="position:absolute;right:16px;top:16px;width:262px;background:rgba(22,24,31,.92);border:1px solid #2c313d;border-radius:12px;padding:10px 12px">'
             '<div style="display:flex;align-items:center;gap:8px;margin-bottom:6px">%s<div style="font-weight:600;color:#f7f8fb;font-size:12.5px">Пакет помех</div><div class="sp"></div>'
             '<span class="num">6</span><span class="unit">/мин</span></div>%s%s%s%s%s%s'
             '<div style="height:1px;background:#2c313d;margin:6px 0"></div><div class="note">Построено 14 из 23. Снаружи: Желчь 900 мБ, Белый шум 1 200 мБ и ещё 3.</div></div>') % (
        slot(ico('packet', 16), 24), brow('perforator', 'Перфоратор', 'I', 5, 8), brow('seq', 'Линия сборки', '', 2, 2), brow('etch', 'Травильный бак', '', 0, 4),
        brow('uv', 'УФ-камера', '', 4, 4), brow('slicer', 'Слайсер', '', 2, 2), brow('press', 'Металлический пресс', '', 1, 3))
    world = ('<div style="position:absolute;left:680px;top:56px;width:560px;height:688px;border-radius:14px;overflow:hidden;border:1px solid rgba(255,255,255,.18);'
             'background:linear-gradient(180deg,#5d7fa8 0%%,#3d5a7c 32%%,#4d6b3f 60%%,#2f3f2a 100%%)">%s'
             '<div style="position:absolute;left:50%%;bottom:14px;transform:translateX(-50%%);display:flex;gap:2px">%s</div></div>') % (
        board, ''.join('<div style="width:36px;height:36px;background:rgba(0,0,0,.45);border:2px solid rgba(255,255,255,.25)"></div>' for _ in range(9)))
    caps = (cap(40, 20, '1. Кнопка «Темп» в карточке предмета') + cap(40, 330, '2. Правая кнопка по предмету') + cap(320, 330, '3. Ссылка из книги и справки') +
            cap(680, 20, '4. «Закрепить целью»: список машин на доске поверх мира, клик отмечает построенную') +
            cap(40, 572, 'Калькулятор открывается с этим предметом и последним темпом. Цель из книги приносит темп и название: '
                         'ссылка [[rate:prolom:packet_hold]] или пункт в справке понятия. На доске игрок видит, что ещё построить, '
                         'и сам отмечает построенное; считать машины в мире калькулятор не берётся.', 600))
    write('09_entry', page('09 входы и доска', card + menu + book + world + caps))


# ---- 10: тесный экран 960×540 (сжатая база 480×270) ----

def p10():
    root, t = packet_tree()
    out = []

    def walk(n, depth):
        kind = n.get('kind', 'machine')
        sub = ''
        if n.get('machine'):
            sub = n['machine'] + (' · ступень ' + n['tier'] if n.get('tier') else '') + (' · ' + n['manual'] if n.get('manual') else '')
        elif n.get('tags'):
            sub = n['tags'][0][1]
        cnt = ''
        if n.get('count'):
            exact, c, load = n['count']
            cnt = ('<div style="width:92px;text-align:right">%s<span class="num">%d</span></div><div style="width:68px;text-align:right;font-size:11.5px;color:#8b93a5">%d%%</div>') % (
                '' if abs(exact - c) < 1e-9 else '<span class="exact">%s</span>&nbsp;&nbsp;' % num(exact), c, round(load * 100))
        else:
            cnt = '<div style="width:160px"></div>'
        out.append(('<div class="row %s" style="height:34px;padding-left:%dpx">%s<div style="margin-left:8px"><div class="nm">%s</div><div class="sb">%s</div></div><div class="sp"></div>'
                    '<div style="width:110px;text-align:right"><span class="num">%s</span> <span class="unit">%s</span></div>%s</div>') % (
            'raw' if kind in ('raw', 'ready') else '', 8 + depth * 18, slot('<div style="width:16px;height:16px"><div style="transform:scale(.5);transform-origin:0 0">%s</div></div>' % n['icon'], 24), n['name'], sub or n.get('sub', ''), n['rate'], n.get('unit', '/мин'), cnt))
        for k in n.get('children', []):
            walk(k, depth + 1)

    walk(root, 0)
    head = ('<div class="head" style="height:52px">%s<div><div class="tt" style="font-size:15px">Пакет помех</div><div class="st">Калькулятор темпа</div></div><div class="sp"></div>'
            '<div class="btn" style="height:26px;background:#343a48;color:#f7f8fb">Удержание 6 %s</div>%s<div class="btn sq ghost">%s</div></div>') % (
        slot(ico('packet', 16), 32), svg('down', 11, '#8b93a5'), rate_control('6'), svg('x', 13, '#8b93a5'))
    bar = ('<div class="bar" style="height:40px"><div class="tabs" style="height:40px"><div class="tab on">Дерево</div><div class="tab">Машины<span class="n">6</span></div><div class="tab">Отчёт</div></div>'
           '<div class="sp"></div><div class="btn" style="height:26px">Ступень I, без присадок %s</div></div>') % svg('down', 11, '#8b93a5')
    cols = ('<div class="cols" style="height:24px"><div class="lbl" style="flex:1;padding-left:6px">Что и чем делается</div><div class="lbl" style="width:110px;text-align:right">Темп</div>'
            '<div class="lbl" style="width:92px;text-align:right">Машин</div><div class="lbl" style="width:68px;text-align:right">Загрузка</div></div>')
    sep = '<span style="color:#343a48;margin:0 10px">|</span>'
    foot = ('<div style="height:48px;flex:none;border-top:1px solid #2c313d;background:#16181f;display:flex;align-items:center;padding:0 12px 0 16px;gap:8px;font-size:12px">'
            '<span class="num">23</span> <span class="unit">машины</span>%s<span class="num">4 960</span> <span class="unit">FE/т</span>%s<span class="num">768</span> <span class="unit">SU</span>%s'
            '<span class="unit">снаружи 5, отходов нет</span><div class="sp"></div><div class="btn">Итог</div><div class="btn pri">%s Закрепить целью</div></div>') % (
        sep, sep, sep, svg('pin', 12, '#15181f'))
    win = ('<div class="win" style="left:160px;top:150px;width:960px;height:540px">%s%s<div class="main">%s<div class="rows">%s</div></div>%s</div>') % (
        head, bar, cols, ''.join(out), foot)
    caps = (cap(160, 60, 'Тесный экран 960×540, сжатая база 480×270. Боковая панель свёрнута в строку итога, машина и ступень ушли в подпись строки, '
                         'ступень с присадками и модулями собраны в один список. Кнопка «Итог» открывает ту же панель поверх.', 960))
    write('10_compact', page('10 тесный экран', win + caps))


# ---- 00: общий лист ----

SHEET = [
    ('01_tree', '01. Дерево: темп, машины, загрузка, итог справа'),
    ('02_step', '02. Шаг: рецепт, ступень, модули, присадки'),
    ('03_recipe', '03. Выбор рецепта с числом машин у каждого'),
    ('04_compare', '04. Сравнение с запомненным вариантом'),
    ('05_machines', '05. Вкладка «Машины»: что строить'),
    ('06_loop', '06. Жидкая цель, контур и отходы (числа gen/flows)'),
    ('07_report', '07. Отчёт для сверки с моделью сборки'),
    ('08_states', '08. Состояния: без цели, расчёт, нет времени, потолок'),
    ('09_entry', '09. Входы в окно и цель на доске'),
    ('10_compact', '10. Тесный экран 960×540'),
]


def p00():
    cells = ''.join('<div><img src="../%s.png" style="width:632px;height:395px;display:block;border-radius:6px;border:1px solid #2c313d">'
                    '<div style="font-size:14px;color:#e6e8ee;line-height:26px;white-space:nowrap">%s</div></div>' % c for c in SHEET)
    legend = ('<div style="grid-column:span 2;padding:6px 4px;font-size:15px;line-height:23px;color:#8b93a5"><b style="color:#f7f8fb;font-weight:600">Что решает окно.</b> '
              'Игрок называет, что нужно и сколько в минуту, калькулятор показывает дерево линии, число машин на каждом шаге и что возить снаружи.<br>'
              '<b style="color:#f7f8fb;font-weight:600">Что учитывает.</b> Ступень, модули и присадки машин RYSMachines из их паспорта, потолки, выбор рецепта, готовые полуфабрикаты, '
              'контуры отходов, темп вручную там, где у рецепта нет времени.<br>'
              '<b style="color:#f7f8fb;font-weight:600">Счёт.</b> Спрос идёт вниз по точной потребности, машин берётся целое вверх: тот же счёт, что в gen/flows сборки. '
              'Числа линии «Пакет помех» условные, линии «Каркас: жар» настоящие.</div>')
    html = ('<!doctype html><html lang="ru"><head><meta charset="utf-8"><title>00 лист</title><style>%s body{width:2000px;height:1730px;background:#101217;overflow:hidden}</style></head>'
            '<body><div style="padding:10px 20px 0;height:34px;font-family:\'Space Grotesk\',Inter;font-weight:600;font-size:20px;color:#f7f8fb">'
            'Калькулятор темпа · RYSIndex · задача 8.7 <span style="font-family:Inter;font-weight:400;font-size:14px;color:#8b93a5">макеты 1280×800, тема slate</span></div>'
            '<div style="display:grid;grid-template-columns:repeat(3,632px);gap:0 32px;padding:0 20px">%s%s</div></body></html>') % (ui.CSS, cells, legend)
    write('00_sheet', html)


def main():
    for f in (p01, p02, p03, p04, p05, p06, p07, p08, p09, p10, p00):
        f()


if __name__ == '__main__':
    main()

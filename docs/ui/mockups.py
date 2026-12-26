#!/usr/bin/env python3
"""Draws the concept mockups. Run from the repository root: python3 docs/ui/mockups.py && node docs/ui/render.js"""
from pathlib import Path

OUT = Path(__file__).parent

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:Roboto,'Noto Sans',system-ui,sans-serif;background:#E9E7EF;color:#1C1B20;padding:28px;width:max-content}
h1{font-size:20px;margin-bottom:4px} .sub{color:#5F5B68;font-size:13px;margin-bottom:20px}
.row{display:flex;gap:28px;align-items:flex-start}
.col{width:360px} .cap{font-weight:700;font-size:13px;margin-bottom:8px;color:#4F46B8}
.notes{font-size:12px;color:#44414D;margin-top:10px;line-height:1.5;padding-left:16px}
.phone{width:360px;height:740px;background:#FCFBFF;border-radius:36px;overflow:hidden;position:relative;border:6px solid #2A2930}
.pad{padding:22px 16px}
.date{font-size:12px;color:#5F5B68;letter-spacing:.4px}
.title{font-size:32px;font-weight:700;letter-spacing:-.6px}
.head{display:flex;justify-content:space-between;align-items:center}
.gear{width:40px;height:40px;border-radius:20px;background:#EFEDF6;display:grid;place-items:center;font-size:18px}
.bar{height:8px;border-radius:4px;background:#E4E0F0;margin:10px 0 4px;overflow:hidden} .bar i{display:block;height:100%;width:20%;background:#4F46B8}
.small{font-size:12px;color:#5F5B68}
.sec{font-size:12px;font-weight:700;margin:16px 4px 6px;color:#5F5B68} .sec.red{color:#B3261E}
.card{background:#F1EFF8;border-radius:20px;padding:4px 6px}
.task{display:flex;gap:10px;align-items:center;padding:10px 6px;min-height:58px}
.task+.task{border-top:1px solid #E0DCEB}
.ring{width:24px;height:24px;border-radius:12px;border:2px solid #8A8794;flex:none;display:grid;place-items:center;font-size:13px;font-weight:800}
.hi{border:3px solid #C2410C;color:#C2410C} .med{border:2.5px solid #B7791F;color:#8A4B00}
.name{font-size:16px;font-weight:500} .meta{font-size:12px;color:#5F5B68;margin-top:2px}
.pill{display:inline-block;padding:2px 8px;border-radius:8px;background:#E4E0F0;font-size:11px;font-weight:600;color:#2A2560;margin-right:4px}
.pill.red{background:#FCE8E6;color:#B3261E}
.nav{position:absolute;bottom:0;left:0;right:0;height:72px;background:#F1EFF8;display:flex;justify-content:space-around;align-items:center;font-size:11px;color:#5F5B68;text-align:center}
.nav b{color:#2A2560} .nav b span{background:#E4E0F0;border-radius:12px;padding:2px 14px}
.add{position:absolute;bottom:84px;left:16px;right:16px;height:52px;border-radius:26px;background:#fff;box-shadow:0 4px 16px #4f46b833;display:flex;align-items:center;padding:0 6px 0 18px;color:#5F5B68;font-size:15px}
.add .mic{margin-left:auto;margin-right:6px;font-size:18px} .add .plus{width:40px;height:40px;border-radius:20px;background:#4F46B8;color:#fff;display:grid;place-items:center;font-size:24px}
.scrim{position:absolute;inset:0;background:#0006}
.sheet{position:absolute;bottom:0;left:0;right:0;background:#FCFBFF;border-radius:28px 28px 0 0;padding:14px 18px 20px}
.grab{width:32px;height:4px;border-radius:2px;background:#C9C5D4;margin:0 auto 14px}
.input{font-size:19px;font-weight:500;border-bottom:2px solid #4F46B8;padding-bottom:10px;line-height:1.7}
mark{background:#E4E0F0;border-radius:6px;padding:1px 5px;color:#2A2560}
.chips{display:flex;flex-wrap:wrap;gap:8px;margin:14px 0}
.chip{border:1px solid #D5D1E0;border-radius:12px;padding:8px 12px;font-size:13px} .chip.on{background:#E4E0F0;border-color:#E4E0F0;font-weight:700}
.btn{height:48px;border-radius:24px;background:#4F46B8;color:#fff;display:grid;place-items:center;font-weight:700}
.empty{text-align:center;padding:70px 26px 0} .art{width:96px;height:96px;border-radius:32px;background:#E4E0F0;margin:0 auto 20px;display:grid;place-items:center;font-size:44px;color:#4F46B8}
.empty h2{font-size:20px;margin-bottom:8px} .empty p{color:#5F5B68;font-size:14px;line-height:1.5;margin-bottom:20px}
.ghost{height:44px;border-radius:22px;border:1px solid #D5D1E0;display:grid;place-items:center;font-size:14px;margin-top:10px;color:#2A2560;font-weight:600}
.wall{width:360px;border-radius:28px;padding:14px;background:linear-gradient(160deg,#F9A26C,#6C7BF5 55%,#B452D6)}
.widget{background:#F4F2F8;border-radius:28px;padding:16px;margin-bottom:14px}
.wadd{width:44px;height:44px;border-radius:16px;background:#4F46B8;color:#fff;display:grid;place-items:center;font-size:26px}
.tom{margin-left:auto;font-size:11px;font-weight:700;color:#2A2560;background:#E4E0F0;border-radius:10px;padding:8px 9px;white-space:nowrap}
"""


def task(ring, name, meta, extra=""):
    mark = {"hi": "!", "med": ""}.get(ring, "")
    return f'<div class="task"><div class="ring {ring}">{mark}</div><div><div class="name">{name}</div><div class="meta">{meta}</div></div>{extra}</div>'


def nav():
    return '<div class="nav"><b><span>☰</span><br>Today</b><div>▦<br>Upcoming</div><div>☾<br>Someday</div><div>✦<br>Ideas</div></div>'


HOME = f"""<div class="phone"><div class="pad">
<div class="head"><div><div class="date">FRIDAY, 18 DEC</div><div class="title">Today</div></div><div class="gear">⚙</div></div>
<div class="bar"><i></i></div><div class="small">1 of 5 done · next at 6:00 PM</div>
<div class="sec red">CARRIED OVER · 1</div><div class="card">{task("med","Call the bank about card",'<span class="pill red">2 days</span>Medium priority')}</div>
<div class="sec">TODAY · 3</div><div class="card">
{task("", "Buy groceries", "6:00 PM · Weekly")}
{task("hi", "Submit quarterly report", "11:59 PM · High priority")}
{task("", "Read 20 pages", "Daily")}</div>
<div class="sec">✓ DONE · 1 ⌄</div>
</div>
<div class="add">Add a task…<span class="mic">🎙</span><span class="plus">+</span></div>{nav()}</div>"""

QUICK = f"""<div class="phone"><div class="pad"><div class="title">Today</div></div><div class="scrim"></div>
<div class="sheet"><div class="grab"></div>
<div class="input">Pay bill <mark>tomorrow</mark> <mark>6pm</mark> <mark>!high</mark></div>
<div class="chips"><span class="chip on">✓ Tomorrow</span><span class="chip on">◷ 6:00 PM</span><span class="chip on">⚑ High</span><span class="chip">⟳ Repeat</span><span class="chip">📎 Attach</span><span class="chip">≡ Notes</span></div>
<div class="small" style="margin-bottom:12px">Reminds you at 5:30 PM tomorrow</div>
<div class="btn">Add task</div></div></div>"""

EMPTY = f"""<div class="phone"><div class="pad"><div class="head"><div><div class="date">FRIDAY, 18 DEC</div><div class="title">Today</div></div><div class="gear">⚙</div></div>
<div class="empty"><div class="art">✓</div><h2>Nothing planned today</h2><p>Type a task the way you would say it, like “call mum 7pm”.</p>
<div class="btn">Add your first task</div><div class="ghost">Put Pocket Todo on your home screen</div></div></div>{nav()}</div>"""

WIDGET = f"""<div class="wall">
<div class="widget"><div class="head"><div><div style="font-size:22px;font-weight:700">Today</div><div class="small">1 of 5 done</div></div><div class="wadd">+</div></div>
<div class="bar"><i></i></div>
{task("med","Call the bank about card",'<span class="pill red">2 days</span>','<span class="tom">Tomorrow</span>')}
{task("","Buy groceries","6:00 PM",'<span class="tom">Tomorrow</span>')}
{task("hi","Submit quarterly report","11:59 PM",'<span class="tom">Tomorrow</span>')}
<div class="small" style="text-align:center;padding-top:6px">+1 more · 1 / 2 ›</div></div>
<div class="widget" style="display:flex;gap:12px;align-items:center;margin:0"><div class="ring med"></div><div><div class="small">Next up · 4 left</div><div class="name">Call the bank about card</div></div><div class="wadd" style="margin-left:auto">+</div></div>
</div>"""


def page(title, sub, columns):
    cols = "".join(
        f'<div class="col"><div class="cap">{c}</div>{body}<ul class="notes">{"".join(f"<li>{n}</li>" for n in notes)}</ul></div>'
        for c, body, notes in columns
    )
    return f'<!doctype html><meta charset="utf-8"><style>{CSS}</style><h1>{title}</h1><div class="sub">{sub}</div><div class="row">{cols}</div>'


current = "../../app/src/test/snapshots/images"  # relative, so the HTML works in any checkout
home_now = f'<img style="width:360px;border-radius:24px" src="{current}/io.github.kkedia803.pockettodo.screens_AppScreenshotTest_home.png">'

(OUT / "home.html").write_text(page("Home screen", "Concept only. Sample data.", [
    ("NOW", home_now, ["Three unlabeled icons; History appears twice.", "Carried-over tasks look like any other row."]),
    ("PROPOSED", HOME, ["Progress bar for the day.", "Carried-over tasks grouped first.", "One entry point for adding, with voice.", "One settings button; History moves under Done."]),
]))
(OUT / "screens.html").write_text(page("Quick add, first run and widget", "Concept only. Sample data.", [
    ("QUICK ADD", QUICK, ["Understood words are highlighted in place.", "Less-used options are chips, not sections.", "Says when the reminder will fire."]),
    ("FIRST RUN", EMPTY, ["Teaches plain-language input.", "Offers the widget, the main reason to install."]),
    ("WIDGET", WIDGET, ["“Tomorrow” in words instead of ».", "“!” marks high priority, so it isn't colour alone.", "Tabs and mic removed to give tasks room (test this)."]),
]))

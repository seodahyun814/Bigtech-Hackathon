"""리포트핏 앱 그림·아이콘 원본.

한 곳에 정의한 도형으로 두 가지를 만든다.
  - 안드로이드 벡터 드로어블: android/app/src/main/res/drawable/{ic_,illus_}*.xml
  - 피그마에 끌어다 놓을 SVG:  docs/android/design/assets/*.svg

그림을 고치려면 이 파일을 고치고 다시 실행한다:  python android/design/make_assets.py
색은 웹(static/css)과 같은 브랜드 색을 쓴다.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DRAWABLE = ROOT / "android/app/src/main/res/drawable"
SVG_DIR = ROOT / "docs/android/design/assets"

# 브랜드 색 (static/css 의 --teal, --navy 등과 같다)
TEAL = "#27B6A4"
TEAL6 = "#1A8F81"
TEAL50 = "#E7F7F4"
NAVY = "#142B46"
LINE = "#CDD6E1"
GRAY = "#E9EEF3"
AMBER = "#F2A65A"
WHITE = "#FFFFFF"
SLATE = "#3A4F6A"


# ---------- 도형 도우미 ----------

def rr(x, y, w, h, r):
    """둥근 사각형"""
    r = min(r, w / 2, h / 2)
    return (f"M{x + r:g},{y:g} h{w - 2 * r:g} a{r:g},{r:g} 0 0 1 {r:g},{r:g} v{h - 2 * r:g} "
            f"a{r:g},{r:g} 0 0 1 {-r:g},{r:g} h{-(w - 2 * r):g} a{r:g},{r:g} 0 0 1 {-r:g},{-r:g} "
            f"v{-(h - 2 * r):g} a{r:g},{r:g} 0 0 1 {r:g},{-r:g} z")


def circle(cx, cy, r):
    return f"M{cx - r:g},{cy:g} a{r:g},{r:g} 0 1 0 {2 * r:g},0 a{r:g},{r:g} 0 1 0 {-2 * r:g},0 z"


def star(cx, cy, r):
    k = r * 0.3
    pts = [(cx, cy - r), (cx + k, cy - k), (cx + r, cy), (cx + k, cy + k), (cx, cy + r), (cx - k, cy + k), (cx - r, cy), (cx - k, cy - k)]
    return "M" + " L".join(f"{x:g},{y:g}" for x, y in pts) + " z"


def fill(d, color):
    return {"d": d, "fill": color}


def stroke(d, color, width, fill_color=None):
    return {"d": d, "stroke": color, "width": width, "fill": fill_color}


def phone(x=82, y=18, w=76, h=150, r=14, sw=3):
    return [stroke(rr(x, y, w, h, r), NAVY, sw, WHITE), fill(rr(x + w / 2 - 10, y + 8, 20, 4, 2), LINE)]


# ---------- 아이콘 (24x24, 선 2px, 화면에서 색을 입힌다) ----------

ICONS = {
    "mic": ["M12,3 a3,3 0 0 0 -3,3 v6 a3,3 0 0 0 6,0 v-6 a3,3 0 0 0 -3,-3 z", "M19,11 v1 a7,7 0 0 1 -14,0 v-1", "M12,19 v3"],
    "back": ["M15,18 l-6,-6 l6,-6"],
    "chevron_right": ["M9,6 l6,6 l-6,6"],
    "check": ["M5,12.5 l4.5,4.5 l9.5,-10"],
    "close": ["M6,6 l12,12", "M18,6 l-12,12"],
    "edit": ["M4,20 h4 l10.5,-10.5 a2.1,2.1 0 0 0 -3,-3 l-10.5,10.5 z", "M13.5,7.5 l3,3"],
    "lock": [rr(5, 11, 14, 10, 2), "M8,11 v-3 a4,4 0 0 1 8,0 v3"],
    "no_send": [circle(12, 12, 9), "M5.6,5.6 l12.8,12.8"],
    "sparkle": [star(11, 10, 7), star(19, 18, 3)],
    "device": [rr(6, 2, 12, 20, 2), "M11,18 h2"],
    "trash": ["M4,7 h16", "M10,11 v6", "M14,11 v6", "M6,7 l1,12 a2,2 0 0 0 2,2 h6 a2,2 0 0 0 2,-2 l1,-12", "M9,7 v-3 h6 v3"],
    "share": ["M12,3 v12", "M8,7 l4,-4 l4,4", "M5,12 v7 a2,2 0 0 0 2,2 h10 a2,2 0 0 0 2,-2 v-7"],
    "chat": ["M5,4 h14 a2,2 0 0 1 2,2 v9 a2,2 0 0 1 -2,2 h-8 l-5,4 v-4 h-1 a2,2 0 0 1 -2,-2 v-9 a2,2 0 0 1 2,-2 z"],
    "file": ["M6,2 h8 l5,5 v13 a2,2 0 0 1 -2,2 h-11 a2,2 0 0 1 -2,-2 v-16 a2,2 0 0 1 2,-2 z", "M14,2 v5 h5", "M8,13 h8", "M8,17 h5"],
    "image": [rr(3, 4, 18, 16, 2), "M3,17 l5,-5 l5,5", "M13,15 l3,-3 l5,5", circle(15.5, 8.5, 1.5)],
    "warning": ["M12,3.5 l9.5,17 h-19 z", "M12,10 v4.5", "M12,17.5 v0.5"],
    "eye": ["M2,12 c2.5,-5 6,-7 10,-7 c4,0 7.5,2 10,7 c-2.5,5 -6,7 -10,7 c-4,0 -7.5,-2 -10,-7 z", circle(12, 12, 3)],
    "shield": ["M12,3 l8,3 v6 c0,5 -3.5,8 -8,9.5 c-4.5,-1.5 -8,-4.5 -8,-9.5 v-6 z", "M8.5,12 l2.5,2.5 l4.5,-5"],
    "money": [rr(2.5, 6, 19, 12, 2), circle(12, 12, 2.8), "M6,9.5 v0.5", "M18,14 v0.5"],
    "calendar": [rr(4, 5, 16, 15, 2), "M4,10 h16", "M8,3 v4", "M16,3 v4"],
    "store": ["M4,9 l1.5,-5 h13 l1.5,5 z", "M4,9 v1.5 a2.7,2.7 0 0 0 5.3,0.5 a2.7,2.7 0 0 0 5.4,0 a2.7,2.7 0 0 0 5.3,-0.5 v-1.5", "M5.5,13 v7 h13 v-7"],
    "person": [circle(12, 8, 4), "M4.5,21 c0,-4 3.4,-6.5 7.5,-6.5 c4.1,0 7.5,2.5 7.5,6.5"],
    "text": ["M4,6 h16", "M4,12 h16", "M4,18 h10"],
    "plus": ["M12,5 v14", "M5,12 h14"],
    "settings": [circle(12, 12, 3), "M12,2.5 v3", "M12,18.5 v3", "M2.5,12 h3", "M18.5,12 h3", "M5.3,5.3 l2.1,2.1", "M16.6,16.6 l2.1,2.1", "M5.3,18.7 l2.1,-2.1", "M16.6,7.4 l2.1,-2.1"],
}


# ---------- 일러스트 ----------

def illus_hero():  # 첫 화면: 말하면 → 채팅 증거를 지켜 정리
    s = [fill(circle(120, 92, 80), TEAL50)]
    s += phone()
    s += [fill(rr(92, 44, 40, 14, 7), GRAY), fill(rr(108, 66, 40, 14, 7), TEAL), fill(rr(92, 88, 34, 14, 7), GRAY),
          fill(rr(114, 110, 34, 14, 7), TEAL), fill(rr(92, 132, 44, 14, 7), GRAY)]
    # 말풍선(음성)
    s += [stroke(rr(22, 70, 52, 32, 16), NAVY, 3, WHITE), stroke("M38,101 l-6,11 l14,-9", NAVY, 3, WHITE),
          fill(rr(34, 82, 4, 8, 2), TEAL), fill(rr(42, 77, 4, 18, 2), TEAL), fill(rr(50, 80, 4, 12, 2), TEAL), fill(rr(58, 83, 4, 6, 2), TEAL)]
    # 방패
    s += [fill("M178,96 l26,9 v17 c0,16 -11,27 -26,32 c-15,-5 -26,-16 -26,-32 v-17 z", NAVY),
          stroke("M167,124 l8,8 l15,-16", WHITE, 5)]
    s += [fill(star(54, 40, 9), AMBER), fill(star(198, 52, 6), TEAL), fill(star(64, 146, 5), AMBER)]
    return 240, 180, s


def illus_consent():  # 고지: 고른 채팅방만, 잠금
    s = [fill(circle(120, 92, 80), TEAL50)]
    s += phone()
    s += [fill(rr(92, 44, 40, 14, 7), GRAY), fill(rr(108, 62, 40, 14, 7), GRAY), fill(rr(96, 82, 48, 16, 8), TEAL),
          fill(rr(92, 104, 34, 14, 7), GRAY), fill(rr(114, 124, 34, 14, 7), GRAY)]
    s += [stroke(circle(152, 90, 24), NAVY, 4), stroke("M169,107 l16,16", NAVY, 8)]
    s += [stroke("M48,112 v-8 a12,12 0 0 1 24,0 v8", NAVY, 5), fill(rr(40, 110, 40, 32, 7), NAVY), fill(circle(60, 124, 4), WHITE),
          fill(rr(58, 126, 4, 8, 2), WHITE)]
    s += [fill(star(196, 40, 7), AMBER), fill(star(46, 60, 5), TEAL)]
    return 240, 180, s


def tile_chat():
    s = [fill(circle(48, 48, 44), TEAL50),
         fill(rr(14, 20, 52, 32, 12), TEAL), fill("M24,48 l-4,14 l15,-11 z", TEAL),
         fill(circle(29, 36, 3.5), WHITE), fill(circle(40, 36, 3.5), WHITE), fill(circle(51, 36, 3.5), WHITE),
         stroke(rr(40, 46, 42, 28, 12), NAVY, 3, WHITE), stroke("M72,72 l4,10 l-12,-8", NAVY, 3, WHITE),
         fill(rr(48, 56, 22, 4, 2), LINE), fill(rr(48, 63, 14, 4, 2), LINE)]
    return 96, 96, s


def tile_file():
    s = [fill(circle(48, 48, 44), TEAL50),
         stroke("M30,14 h26 l14,14 v48 a4,4 0 0 1 -4,4 h-36 a4,4 0 0 1 -4,-4 v-58 a4,4 0 0 1 4,-4 z", NAVY, 3, WHITE),
         stroke("M56,14 v14 h14", NAVY, 3),
         fill(rr(34, 40, 28, 4, 2), LINE), fill(rr(34, 49, 22, 4, 2), LINE),
         fill(rr(44, 58, 34, 22, 8), AMBER), fill(circle(53, 69, 2.6), WHITE), fill(circle(61, 69, 2.6), WHITE), fill(circle(69, 69, 2.6), WHITE)]
    return 96, 96, s


def tile_photo():
    s = [fill(circle(48, 48, 44), TEAL50),
         fill(rr(30, 18, 48, 40, 6), LINE),
         stroke(rr(18, 30, 50, 42, 6), NAVY, 3, WHITE),
         fill("M22,68 l14,-15 l10,10 l6,-6 l12,11 v2 a2,2 0 0 1 -2,2 h-38 a2,2 0 0 1 -2,-2 z", TEAL),
         fill(circle(55, 42, 5), AMBER)]
    return 96, 96, s


def small_phone():
    return [fill(circle(80, 60, 54), TEAL50), stroke(rr(56, 8, 48, 104, 10), NAVY, 2.5, WHITE), fill(rr(73, 14, 14, 3, 1.5), LINE)]


def step_open():  # 1. 채팅방 열기
    s = small_phone()
    for i, y in enumerate([30, 48, 66, 84]):
        if i == 2:
            s.append(stroke(rr(60, y - 8, 40, 16, 4), TEAL, 2, TEAL50))
        s += [fill(circle(67, y, 4.5), TEAL if i == 2 else LINE), fill(rr(75, y - 4, 22, 3.5, 1.75), NAVY if i == 2 else LINE),
              fill(rr(75, y + 1, 14, 3, 1.5), LINE)]
    s += [stroke(circle(94, 70, 9), AMBER, 2.5), fill(circle(94, 70, 4), AMBER)]
    return 160, 120, s


def step_button():  # 2. 오른쪽 [여기서부터 모으기] 누르기
    s = small_phone()
    s += [fill(rr(62, 26, 26, 8, 4), GRAY), fill(rr(72, 40, 26, 8, 4), TEAL), fill(rr(62, 54, 20, 8, 4), GRAY),
          fill(rr(62, 88, 24, 8, 4), GRAY)]
    s += [fill(rr(82, 46, 42, 42, 7), NAVY), fill(rr(87, 52, 26, 3, 1.5), WHITE), fill(rr(87, 60, 32, 10, 4), TEAL),
          fill(rr(87, 74, 32, 8, 4), SLATE)]
    s += [stroke(circle(108, 65, 9), AMBER, 2.5), fill(circle(108, 65, 3.5), AMBER)]
    return 160, 120, s


def step_scroll():  # 3. 알아서 위로 넘기며 모음
    s = small_phone()
    s += [fill(rr(62, 24, 26, 8, 4), GRAY), fill(rr(72, 38, 26, 8, 4), TEAL), fill(rr(62, 52, 20, 8, 4), GRAY),
          fill(rr(70, 66, 28, 8, 4), TEAL), fill(rr(62, 80, 24, 8, 4), GRAY), fill(rr(72, 94, 26, 8, 4), TEAL)]
    s += [stroke("M124,92 v-56", TEAL6, 4), stroke("M114,46 l10,-10 l10,10", TEAL6, 4)]
    s += [stroke(rr(14, 42, 28, 44, 4), LINE, 2, WHITE), stroke(rr(22, 34, 28, 44, 4), NAVY, 2, WHITE),
          fill(rr(27, 42, 14, 4, 2), GRAY), fill(rr(33, 50, 13, 4, 2), TEAL), fill(rr(27, 58, 12, 4, 2), GRAY), fill(rr(33, 66, 13, 4, 2), TEAL)]
    return 160, 120, s


def illus_settings():  # 접근성 설정 켜기
    s = [fill(circle(120, 92, 80), TEAL50)]
    s += phone()
    s += [fill(rr(92, 46, 56, 10, 5), LINE), fill(rr(92, 64, 40, 8, 4), GRAY),
          stroke(rr(90, 84, 60, 26, 7), TEAL, 2.5, WHITE), fill(rr(96, 94, 26, 6, 3), NAVY),
          fill(rr(126, 89, 20, 14, 7), TEAL), fill(circle(139, 96, 5), WHITE),
          fill(rr(92, 122, 50, 8, 4), GRAY), fill(rr(92, 140, 36, 8, 4), GRAY)]
    s += [stroke(circle(146, 104, 11), AMBER, 3), fill(circle(146, 104, 4.5), AMBER)]
    # 접근성 기호(사람)
    s += [fill(circle(58, 72, 22), NAVY), fill(circle(58, 60, 4), WHITE), stroke("M45,67 h26", WHITE, 3.5),
          stroke("M58,67 v10", WHITE, 3.5), stroke("M58,77 l-6,10", WHITE, 3.5), stroke("M58,77 l6,10", WHITE, 3.5)]
    s += [fill(star(196, 44, 7), AMBER)]
    return 240, 180, s


def illus_working():  # 정리 중
    s = [fill(circle(120, 92, 80), TEAL50)]
    s += [stroke(rr(78, 26, 74, 104, 9), NAVY, 3, WHITE),
          fill(rr(90, 42, 44, 6, 3), NAVY), fill(rr(90, 58, 50, 5, 2.5), LINE), fill(rr(90, 70, 40, 5, 2.5), LINE),
          fill(rr(90, 82, 50, 8, 4), TEAL50), fill(rr(90, 84, 34, 4, 2), TEAL), fill(rr(90, 98, 46, 5, 2.5), LINE),
          fill(rr(90, 110, 30, 5, 2.5), LINE)]
    s += [stroke(circle(154, 118, 22), NAVY, 4, WHITE), stroke("M170,134 l16,16", NAVY, 8), fill(rr(144, 115, 20, 5, 2.5), TEAL)]
    s += [fill(star(62, 52, 10), AMBER), fill(star(186, 50, 7), TEAL), fill(star(58, 128, 6), TEAL)]
    return 240, 180, s


def illus_empty():  # 아직 모은 자료 없음
    s = [fill(circle(120, 96, 76), TEAL50)]
    s += [stroke("M70,92 h100 v46 a6,6 0 0 1 -6,6 h-88 a6,6 0 0 1 -6,-6 z", NAVY, 3, WHITE),
          stroke("M70,92 l-16,-22 h46 l16,22 z", NAVY, 3, TEAL50),
          stroke("M170,92 l16,-22 h-46 l-16,22 z", NAVY, 3, TEAL50),
          fill(rr(104, 110, 32, 6, 3), LINE)]
    s += [fill(star(80, 44, 7), AMBER), fill(star(166, 40, 5), TEAL)]
    return 240, 180, s


def illus_done():  # 결과 준비됨
    s = [fill(circle(120, 92, 80), TEAL50)]
    s += [stroke(rr(80, 30, 80, 108, 10), NAVY, 3, WHITE), fill(rr(94, 48, 40, 6, 3), NAVY),
          fill(rr(94, 64, 52, 5, 2.5), LINE), fill(rr(94, 76, 44, 5, 2.5), LINE), fill(rr(94, 88, 52, 5, 2.5), LINE)]
    s += [fill(circle(160, 120, 24), TEAL), stroke("M149,120 l8,8 l14,-15", WHITE, 5)]
    s += [fill(star(60, 56, 9), AMBER), fill(star(188, 52, 6), AMBER), fill(star(64, 134, 5), TEAL)]
    return 240, 180, s


ILLUS = {
    "illus_hero": illus_hero, "illus_consent": illus_consent, "illus_settings": illus_settings,
    "illus_working": illus_working, "illus_empty": illus_empty, "illus_done": illus_done,
    "illus_tile_chat": tile_chat, "illus_tile_file": tile_file, "illus_tile_photo": tile_photo,
    "illus_step_open": step_open, "illus_step_button": step_button, "illus_step_scroll": step_scroll,
}


# ---------- 내보내기 ----------

def vector_xml(w, h, shapes, dp_w=None, dp_h=None):
    out = [f'<?xml version="1.0" encoding="utf-8"?>',
           f'<!-- android/design/make_assets.py 가 만든 파일. 직접 고치지 말고 스크립트를 고친다. -->',
           f'<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           f'    android:width="{dp_w or w}dp" android:height="{dp_h or h}dp"',
           f'    android:viewportWidth="{w}" android:viewportHeight="{h}">']
    for s in shapes:
        attrs = [f'android:pathData="{s["d"]}"']
        attrs.append(f'android:fillColor="{s["fill"]}"' if s.get("fill") else 'android:fillColor="#00000000"')
        if s.get("stroke"):
            attrs += [f'android:strokeColor="{s["stroke"]}"', f'android:strokeWidth="{s["width"]:g}"',
                      'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
        out.append("    <path " + " ".join(attrs) + " />")
    out.append("</vector>")
    return "\n".join(out) + "\n"


def svg(w, h, shapes):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">']
    for s in shapes:
        a = [f'd="{s["d"]}"', f'fill="{s["fill"]}"' if s.get("fill") else 'fill="none"']
        if s.get("stroke"):
            a += [f'stroke="{s["stroke"]}"', f'stroke-width="{s["width"]:g}"', 'stroke-linecap="round"', 'stroke-linejoin="round"']
        out.append("  <path " + " ".join(a) + "/>")
    out.append("</svg>")
    return "\n".join(out) + "\n"


def main():
    DRAWABLE.mkdir(parents=True, exist_ok=True)
    SVG_DIR.mkdir(parents=True, exist_ok=True)
    for name, paths in ICONS.items():
        shapes = [stroke(d, "#000000", 2) for d in paths]
        (DRAWABLE / f"ic_{name}.xml").write_text(vector_xml(24, 24, shapes), encoding="utf-8")
        (SVG_DIR / f"ic_{name}.svg").write_text(svg(24, 24, [dict(s, stroke=NAVY) for s in shapes]), encoding="utf-8")
    for name, make in ILLUS.items():
        w, h, shapes = make()
        (DRAWABLE / f"{name}.xml").write_text(vector_xml(w, h, shapes), encoding="utf-8")
        (SVG_DIR / f"{name}.svg").write_text(svg(w, h, shapes), encoding="utf-8")
    print(f"icons {len(ICONS)}, illustrations {len(ILLUS)}")


if __name__ == "__main__":
    main()

"""Strive's design tokens: the one place their values live.

Run `python3 docs/design/15-tokens/tokens.py` after changing a value. It checks every
text pair's contrast and writes tokens.css, plus tokens.json for the token page's tables,
beside it, and the app's Tokens.kt (strive#30); it writes nothing if a pair fails. CI runs
it and fails if any of the three changed.
Names follow Material 3 so strive#3 can map them one to one onto a Compose theme.
"""
import json
import re
from pathlib import Path

# The 48 colour roles of Material 3's ColorScheme, in kebab case, per scheme.
# Light and dark follow direction B (calm, clear, native); -hc is Increase Contrast.
# dark-hc's primary container stays the deep teal D draws (⋯, the rest line), with its mark at 7:1, not a bright fill (#42).
SCHEMES = {
    "light": {
        "primary": "#08736c", "on-primary": "#ffffff", "primary-container": "#c6efea", "on-primary-container": "#00413d", "inverse-primary": "#5ed6cb",
        "secondary": "#4a6360", "on-secondary": "#ffffff", "secondary-container": "#cce8e4", "on-secondary-container": "#2f4a47",
        "tertiary": "#8a5100", "on-tertiary": "#ffffff", "tertiary-container": "#ffddb8", "on-tertiary-container": "#4a2800",
        "background": "#f2f2f7", "on-background": "#000000", "surface": "#ffffff", "on-surface": "#000000",
        "surface-variant": "#e5e5ea", "on-surface-variant": "#5c5c61", "surface-tint": "#08736c",
        "inverse-surface": "#1c1c1e", "inverse-on-surface": "#f2f2f7",
        "error": "#c4281c", "on-error": "#ffffff", "error-container": "#ffdad6", "on-error-container": "#690005",
        "outline": "#8a8a8f", "outline-variant": "#d1d1d6", "scrim": "#000000",
        "surface-bright": "#ffffff", "surface-dim": "#dcdce1", "surface-container-lowest": "#ffffff", "surface-container-low": "#f7f7fa",
        "surface-container": "#f2f2f7", "surface-container-high": "#e9e9ee", "surface-container-highest": "#e5e5ea",
        "primary-fixed": "#c6efea", "primary-fixed-dim": "#8adfd6", "on-primary-fixed": "#00201e", "on-primary-fixed-variant": "#00504b",
        "secondary-fixed": "#cce8e4", "secondary-fixed-dim": "#b0ccc8", "on-secondary-fixed": "#05201e", "on-secondary-fixed-variant": "#334b48",
        "tertiary-fixed": "#ffddb8", "tertiary-fixed-dim": "#ffb95f", "on-tertiary-fixed": "#2b1700", "on-tertiary-fixed-variant": "#5c3400",
    },
    "dark": {
        "primary": "#40c8bd", "on-primary": "#00201e", "primary-container": "#00504b", "on-primary-container": "#a6f2ea", "inverse-primary": "#08736c",
        "secondary": "#b0ccc8", "on-secondary": "#1b3532", "secondary-container": "#334b48", "on-secondary-container": "#cce8e4",
        "tertiary": "#ffb95f", "on-tertiary": "#472a00", "tertiary-container": "#6a3c00", "on-tertiary-container": "#ffddb8",
        "background": "#000000", "on-background": "#ffffff", "surface": "#1c1c1e", "on-surface": "#ffffff",
        "surface-variant": "#2c2c2e", "on-surface-variant": "#a5a5aa", "surface-tint": "#40c8bd",
        "inverse-surface": "#f2f2f7", "inverse-on-surface": "#1c1c1e",
        "error": "#ffb4ab", "on-error": "#690005", "error-container": "#93000a", "on-error-container": "#ffdad6",
        "outline": "#8e8e93", "outline-variant": "#38383a", "scrim": "#000000",
        "surface-bright": "#3a3a3c", "surface-dim": "#000000", "surface-container-lowest": "#000000", "surface-container-low": "#121214",
        "surface-container": "#1c1c1e", "surface-container-high": "#2c2c2e", "surface-container-highest": "#3a3a3c",
        "primary-fixed": "#c6efea", "primary-fixed-dim": "#8adfd6", "on-primary-fixed": "#00201e", "on-primary-fixed-variant": "#00504b",
        "secondary-fixed": "#cce8e4", "secondary-fixed-dim": "#b0ccc8", "on-secondary-fixed": "#05201e", "on-secondary-fixed-variant": "#334b48",
        "tertiary-fixed": "#ffddb8", "tertiary-fixed-dim": "#ffb95f", "on-tertiary-fixed": "#2b1700", "on-tertiary-fixed-variant": "#5c3400",
    },
    "light-hc": {
        "primary": "#00504b", "on-primary": "#ffffff", "primary-container": "#00504b", "on-primary-container": "#ffffff", "inverse-primary": "#8adfd6",
        "secondary": "#26403d", "on-secondary": "#ffffff", "secondary-container": "#26403d", "on-secondary-container": "#ffffff",
        "tertiary": "#5a3300", "on-tertiary": "#ffffff", "tertiary-container": "#5a3300", "on-tertiary-container": "#ffffff",
        "background": "#f2f2f7", "on-background": "#000000", "surface": "#ffffff", "on-surface": "#000000",
        "surface-variant": "#e5e5ea", "on-surface-variant": "#38383a", "surface-tint": "#00504b",
        "inverse-surface": "#000000", "inverse-on-surface": "#ffffff",
        "error": "#8c1d18", "on-error": "#ffffff", "error-container": "#8c1d18", "on-error-container": "#ffffff",
        "outline": "#545458", "outline-variant": "#8a8a8f", "scrim": "#000000",
        "surface-bright": "#ffffff", "surface-dim": "#dcdce1", "surface-container-lowest": "#ffffff", "surface-container-low": "#f7f7fa",
        "surface-container": "#f2f2f7", "surface-container-high": "#e9e9ee", "surface-container-highest": "#e5e5ea",
        "primary-fixed": "#00504b", "primary-fixed-dim": "#003d39", "on-primary-fixed": "#ffffff", "on-primary-fixed-variant": "#e6fffb",
        "secondary-fixed": "#26403d", "secondary-fixed-dim": "#17302d", "on-secondary-fixed": "#ffffff", "on-secondary-fixed-variant": "#e6fffb",
        "tertiary-fixed": "#5a3300", "tertiary-fixed-dim": "#432500", "on-tertiary-fixed": "#ffffff", "on-tertiary-fixed-variant": "#fff1e3",
    },
    "dark-hc": {
        "primary": "#8aede3", "on-primary": "#000000", "primary-container": "#00504b", "on-primary-container": "#a6f2ea", "inverse-primary": "#00504b",
        "secondary": "#dcf2ef", "on-secondary": "#000000", "secondary-container": "#dcf2ef", "on-secondary-container": "#000000",
        "tertiary": "#ffd8a8", "on-tertiary": "#000000", "tertiary-container": "#ffd8a8", "on-tertiary-container": "#000000",
        "background": "#000000", "on-background": "#ffffff", "surface": "#1c1c1e", "on-surface": "#ffffff",
        "surface-variant": "#2c2c2e", "on-surface-variant": "#d1d1d6", "surface-tint": "#8aede3",
        "inverse-surface": "#ffffff", "inverse-on-surface": "#000000",
        # Design 1's polish 4: error is the destructive text, 7:1 on every container; the swipe slab is a red container
        # with black on it (#ffd1cc for both read as a near-white slab).
        "error": "#ffbdb6", "on-error": "#000000", "error-container": "#ff6961", "on-error-container": "#000000",
        "outline": "#aeaeb2", "outline-variant": "#7c7c80", "scrim": "#000000",
        "surface-bright": "#3a3a3c", "surface-dim": "#000000", "surface-container-lowest": "#000000", "surface-container-low": "#121214",
        "surface-container": "#1c1c1e", "surface-container-high": "#2c2c2e", "surface-container-highest": "#3a3a3c",
        "primary-fixed": "#8aede3", "primary-fixed-dim": "#6fd9cf", "on-primary-fixed": "#000000", "on-primary-fixed-variant": "#002e2b",
        "secondary-fixed": "#dcf2ef", "secondary-fixed-dim": "#c2deda", "on-secondary-fixed": "#000000", "on-secondary-fixed-variant": "#0f2523",
        "tertiary-fixed": "#ffd8a8", "tertiary-fixed-dim": "#ffc47a", "on-tertiary-fixed": "#000000", "on-tertiary-fixed-variant": "#2b1700",
    },
}

# Glass (strive's own, Material has no role for it). Thicker and with a firmer edge under Increase Contrast.
MATERIALS = {
    "light": {"regular": "rgb(255 255 255 / .62)", "thick": "rgb(255 255 255 / .82)", "edge": "rgb(255 255 255 / .7)", "shadow": "0 8px 24px rgb(0 0 0 / .12)"},
    "dark": {"regular": "rgb(28 28 30 / .58)", "thick": "rgb(28 28 30 / .8)", "edge": "rgb(255 255 255 / .1)", "shadow": "0 8px 24px rgb(0 0 0 / .4)"},
    "light-hc": {"regular": "rgb(255 255 255 / .9)", "thick": "rgb(255 255 255 / .96)", "edge": "rgb(0 0 0 / .35)", "shadow": "0 8px 24px rgb(0 0 0 / .2)"},
    "dark-hc": {"regular": "rgb(28 28 30 / .92)", "thick": "rgb(28 28 30 / .97)", "edge": "rgb(255 255 255 / .4)", "shadow": "0 8px 24px rgb(0 0 0 / .5)"},
}

# What a set or a superset is (Carl, 2026-11-03), strive's own: Material has no role for them. A warm-up keeps tertiary's amber.
# Teal stays for what you can tap. Failure is a coral of its own, not error's red; in light and light-hc the contrast rule pulls
# both dark, so failure leans brick-orange where error is crimson.
ACCENTS = {
    "light": {"failure": "#a8391b", "drop": "#7a45c4", "superset": "#1f63c7"},
    "dark": {"failure": "#ff6c47", "drop": "#c79cff", "superset": "#5aa9ff"},
    "light-hc": {"failure": "#7d2a06", "drop": "#55278f", "superset": "#0f428f"},
    "dark-hc": {"failure": "#ffa088", "drop": "#d9a3ff", "superset": "#7cbeff"},
}

# The moments (design 2's warm accents, moments.css), only where something is won. An accent marks an edge, an icon or a
# number on a surface role and never fills a card. Per accent: the edge and icon (3:1), the -text (4.5:1, 7:1 in -hc) and
# the -wash a faint tint is mixed from. The -hc modes get no wash (tint 0 %) and a wider edge.
MOMENTS = {
    "light": {"sun": "#7f5a00", "sun-text": "#7f5a00", "sun-wash": "#ffc933",
              "flame": "#b83c0a", "flame-text": "#b83c0a", "flame-wash": "#ff5a1f",
              "lime": "#3d6b00", "lime-text": "#3d6b00", "lime-wash": "#8ed400"},
    "dark": {"sun": "#ffd23f", "sun-text": "#ffd23f", "sun-wash": "#ffd23f",
             "flame": "#ff6a2b", "flame-text": "#ff8a57", "flame-wash": "#ff6a2b",
             "lime": "#b8f23d", "lime-text": "#c4f55c", "lime-wash": "#b8f23d"},
    "light-hc": {"sun": "#5e4200", "sun-text": "#5e4200", "sun-wash": "#ffd23f",
                 "flame": "#7a2500", "flame-text": "#7a2500", "flame-wash": "#ff7a45",
                 "lime": "#2c4f00", "lime-text": "#2c4f00", "lime-wash": "#8ed400"},
    "dark-hc": {"sun": "#ffe07a", "sun-text": "#ffe38a", "sun-wash": "#ffe07a",
                "flame": "#ff8a57", "flame-text": "#ffc4a6", "flame-wash": "#ff8a57",
                "lime": "#ccff70", "lime-text": "#d6ff8a", "lime-wash": "#ccff70"},
}
MOMENT_TINT = {"light": "14%", "dark": "12%", "light-hc": "0%", "dark-hc": "0%"}
MOMENT_EDGE = {"light": "1.5px", "dark": "1.5px", "light-hc": "2px", "dark-hc": "2px"}

# Design 1's roles, derived from the schemes rather than typed: the next set's row is the scheme's teal at a low alpha, a
# run's route is the teal, and the Dynamic Island, always dark, takes the dark scheme's primary and tertiary in every mode.
NEXT_ROW_ALPHA = {"light": ".1", "dark": ".12", "light-hc": ".12", "dark-hc": ".14"}


def rgb(hex_colour, alpha):
    """'#40c8bd', '.12' as 'rgb(64 200 189 / .12)'."""
    return f"rgb({' '.join(str(int(hex_colour[i:i + 2], 16)) for i in (1, 3, 5))} / {alpha})"


def derived_roles(scheme):
    primary, island = SCHEMES[scheme]["primary"], SCHEMES["dark-hc" if scheme.endswith("-hc") else "dark"]
    return {"state-next-row": rgb(primary, NEXT_ROW_ALPHA[scheme]), "map-route": primary,
            "island-primary": island["primary"], "island-tertiary": island["tertiary"]}


ROLES = {scheme: derived_roles(scheme) for scheme in SCHEMES}

# Apple's text styles under Material 3's names (Q4): weight, size and line height in points.
TYPE = {
    "display-large": (600, 56, 60), "display-medium": (600, 44, 48), "display-small": (600, 34, 41),
    "headline-large": (700, 34, 41), "headline-medium": (400, 28, 34), "headline-small": (400, 22, 28),
    "title-large": (400, 20, 25), "title-medium": (600, 17, 22), "title-small": (600, 15, 20),
    "body-large": (400, 17, 22), "body-medium": (400, 15, 20), "body-small": (400, 13, 18),
    "label-large": (600, 17, 22), "label-medium": (400, 12, 16), "label-small": (400, 11, 13),
}
# San Francisco's tracking per point size, in 1/2048 em, read from SFNS.ttf's trak table with hb-shape (#81): every size the app
# sets text in, so not the 7 sp space in a set's cell, a gap. Only Tokens.kt gets it: Chrome applies the table itself, so in
# tokens.css it would count twice.
TRACKING = {10: 24, 11: 12, 12: 0, 13: -12, 14: -22, 15: -32, 16: -40, 17: -52, 18: -50, 20: -46, 22: -24, 26: 17, 28: 28, 30: 27, 34: 24,
            38: 20, 44: 17, 56: 11}
SPACE = [4, 8, 12, 16, 20, 24, 32, 40, 48]
BLUR = "24px"
SHAPE = {"extra-small": "6px", "small": "10px", "medium": "12px", "large": "16px", "large-increased": "20px", "extra-large": "28px", "full": "9999px"}

# Component values from strive#16, all Strive's own. Sizes: the 44-point tap area Apple asks for, icons, the rest timer's ring.
SIZE = {"touch": "44px", "icon": "24px", "ring-small": "64px"}
# Lines: a list's hairline and a focused field's ring.
BORDER = {"hairline": ".5px", "focus": "2px"}
# States (Q2): a press shrinks and dims; disabled fades; the scrim dims what is behind a sheet or a dialog.
STATE = {"pressed-scale": ".96", "pressed-opacity": ".8", "disabled-opacity": ".4", "scrim-opacity": ".32", "veil-opacity": ".08"}
# Motion (Q2): press in fast, spring back with a little overshoot, fade colours.
MOTION = {"press": "100ms ease-out", "release": "350ms cubic-bezier(.3, 1.4, .5, 1)", "fade": "250ms ease-out", "spin": "900ms linear infinite", "tick": "1s linear", "stagger": "40ms"}

# Text pairs that must stay readable: (text, background). Standard schemes need WCAG AA, 4.5:1;
# Increase Contrast aims for AAA, 7:1 (Q6).
SURFACES = ["background", "surface", "surface-dim", "surface-bright", "surface-container-lowest", "surface-container-low",
            "surface-container", "surface-container-high", "surface-container-highest", "surface-variant"]
PAIRS = [(f"on-{r}", r) for r in ["primary", "primary-container", "secondary", "secondary-container", "tertiary",
                                  "tertiary-container", "error", "error-container"]]
PAIRS += [(t, s) for t in ["on-surface", "on-surface-variant"] for s in SURFACES]
PAIRS += [("on-background", "background"), ("inverse-on-surface", "inverse-surface"), ("inverse-primary", "inverse-surface")]
PAIRS += [("primary", s) for s in ["background", "surface", "surface-container-high"]] + [("error", "surface")]
PAIRS += [(f"on-{r}-fixed{v}", f"{r}-fixed{d}") for r in ["primary", "secondary", "tertiary"] for v in ["", "-variant"] for d in ["", "-dim"]]
# Accents colour text and badges on rows (background, surface) and on the set badge (surface-container-high).
ACCENT_PAIRS = [(f"accent-{a}", s) for a in ACCENTS["light"] for s in ["background", "surface", "surface-container-high"]]
# A moment never sits on surface-dim (no rule in bundle.css or moments.css uses it); with it, three text pairs would miss:
# light m-flame-text 4.17:1, light-hc m-sun-text 6.81:1 and m-lime-text 6.91:1.
MOMENT_SURFACES = [s for s in SURFACES if s != "surface-dim"]
MOMENT_ACCENTS = [k for k in MOMENTS["light"] if "-" not in k]
MOMENT_PAIRS = [(f"m-{a}-text", s) for a in MOMENT_ACCENTS for s in MOMENT_SURFACES]
# Borders and icons need 3:1 against what they sit on (WCAG 1.4.11).
NON_TEXT = [("outline", "surface"), ("outline", "background")]
NON_TEXT += [(f"m-{a}", s) for a in MOMENT_ACCENTS for s in MOMENT_SURFACES]


def luminance(hex_colour):
    channels = [int(hex_colour[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    r, g, b = [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in channels]
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    high, low = sorted([luminance(a), luminance(b)], reverse=True)
    return (high + 0.05) / (low + 0.05)


def colours(scheme):
    """A scheme's roles with its accents and moments beside them as accent-* and m-*, so a pair can name any."""
    return {**SCHEMES[scheme], **{f"accent-{k}": v for k, v in ACCENTS[scheme].items()},
            **{f"m-{k}": v for k, v in MOMENTS[scheme].items()}}


def failures():
    found = []
    for name in SCHEMES:
        roles = colours(name)
        text_min = 7.0 if name.endswith("-hc") else 4.5
        for pairs, minimum in [(PAIRS + ACCENT_PAIRS + MOMENT_PAIRS, text_min), (NON_TEXT, 3.0)]:
            for fg, bg in pairs:
                ratio = contrast(roles[fg], roles[bg])
                if ratio < minimum:
                    found.append(f"{name}: {fg} on {bg} is {ratio:.2f}:1, needs {minimum}:1")
    return found


def block(selector, scheme, dark):
    lines = [f"  --color-{role}: {value};" for role, value in SCHEMES[scheme].items()]
    lines += [f"  --material-{key}: {value};" for key, value in MATERIALS[scheme].items()]
    lines += [f"  --accent-{key}: {value};" for key, value in ACCENTS[scheme].items()]
    lines += [f"  --m-{key}: {value};" for key, value in MOMENTS[scheme].items()]
    lines += [f"  --m-tint: {MOMENT_TINT[scheme]};", f"  --m-edge: {MOMENT_EDGE[scheme]};"]
    lines += [f"  --{key}: {value};" for key, value in ROLES[scheme].items()]
    lines.append(f"  color-scheme: {'dark' if dark else 'light'};")
    return f"{selector} {{\n" + "\n".join(lines) + "\n}\n"


def css():
    shared = ['  --font-family: system-ui, -apple-system, "Roboto", sans-serif;']
    shared += [f"  --type-{role}: {w} {s}px/{h}px var(--font-family);" for role, (w, s, h) in TYPE.items()]
    shared += [f"  --space-{n}: {n}px;" for n in SPACE]
    shared += [f"  --shape-{name}: {value};" for name, value in SHAPE.items()]
    shared.append(f"  --material-blur: {BLUR};")
    for group, values in [("size", SIZE), ("border", BORDER), ("state", STATE), ("motion", MOTION)]:
        shared += [f"  --{group}-{name}: {value};" for name, value in values.items()]
    indent = lambda text: "".join(f"  {line}\n" if line else "\n" for line in text.splitlines())
    return "\n".join([
        "/* Generated by tokens.py. Edit the values there and run it; do not edit this file. */",
        ":root {\n" + "\n".join(shared) + "\n}\n",
        "/* Light is the default. Each scheme is also a class, so a page can show all four side by side. */",
        block(":root, .scheme-light", "light", False),
        "@media (prefers-color-scheme: dark) {\n" + indent(block(':root:not([data-theme="light"])', "dark", True)) + "}\n",
        block(':root[data-theme="dark"], .scheme-dark', "dark", True),
        "/* Increase Contrast. */",
        "@media (prefers-contrast: more) and (prefers-color-scheme: light) {\n" + indent(block(':root:not([data-theme="dark"])', "light-hc", False)) + "}\n",
        "@media (prefers-contrast: more) and (prefers-color-scheme: dark) {\n" + indent(block(':root:not([data-theme="light"])', "dark-hc", True)) + "}\n",
        "@media (prefers-contrast: more) {\n" + indent(block(':root[data-theme="light"]', "light-hc", False))
        + indent(block(':root[data-theme="dark"]', "dark-hc", True)) + "}\n",
        block(".scheme-light-hc", "light-hc", False),
        block(".scheme-dark-hc", "dark-hc", True),
    ])


KOTLIN = Path(__file__).parents[3] / "shared/src/commonMain/kotlin/se/carlsmeister/strive/theme/Tokens.kt"


def camel(name):
    head, *rest = re.split(r"-", name)
    return head + "".join(word.capitalize() for word in rest)


def argb(css_colour):
    """'#08736c' or 'rgb(255 255 255 / .62)' as Compose's 0xAARRGGBB."""
    if css_colour.startswith("#"):
        return "0xFF" + css_colour[1:].upper()
    r, g, b, a = re.fullmatch(r"rgb\((\d+) (\d+) (\d+) / ([\d.]+)\)", css_colour).groups()
    return "0x" + "".join(f"{int(v):02X}" for v in [round(float(a) * 255), r, g, b])


def px(value):
    return float(value.removesuffix("px"))


def dp(value):
    number = px(value) if isinstance(value, str) else float(value)
    return f"{number:g}.dp" if number != int(number) else f"{int(number)}.dp"


def easing(name):
    named = {"ease-out": "EaseOut", "linear": "LinearEasing"}
    if name in named:
        return named[name]
    x1, y1, x2, y2 = re.fullmatch(r"cubic-bezier\((.*)\)", name).group(1).split(", ")
    return f"CubicBezierEasing({x1}f, {y1}f, {x2}f, {y2}f)"


def motion(name, value):
    """'350ms cubic-bezier(...)' as a generic tween; 'infinite' repeats; a bare duration is a delay in ms."""
    duration, _, rest = value.partition(" ")
    millis = int(float(duration.removesuffix("ms")) if duration.endswith("ms") else float(duration.removesuffix("s")) * 1000)
    if not rest:
        return f"    const val {camel(name)}Millis = {millis}"
    spec = f"tween<T>({millis}, easing = {easing(rest.removesuffix(' infinite'))})"
    if rest.endswith(" infinite"):
        return f"    fun <T> {camel(name)}(): InfiniteRepeatableSpec<T> = infiniteRepeatable({spec})"
    return f"    fun <T> {camel(name)}(): TweenSpec<T> = {spec}"


def holder(name, doc, fields):
    """An immutable class for one of Strive's own groups, with its values as defaults."""
    lines = [f"/** {doc} */", "@Immutable", f"internal class {name}("]
    lines += [f"    val {field}: {kind} = {value}," for field, kind, value in fields]
    return "\n".join(lines + [")"])


def kotlin():
    shadows = {re.fullmatch(r"0 (\d+)px (\d+)px (rgb\(.*\))", m["shadow"]).groups()[:2] for m in MATERIALS.values()}
    assert len(shadows) == 1, "Tokens.kt assumes one shadow offset and radius for every scheme"
    (shadow_y, shadow_radius), = shadows
    out = [
        "// Generated by docs/design/15-tokens/tokens.py. Edit the values there and run it; do not edit this file.",
        "package se.carlsmeister.strive.theme",
        "",
        *[f"import {i}" for i in [
            "androidx.compose.animation.core.CubicBezierEasing", "androidx.compose.animation.core.EaseOut",
            "androidx.compose.animation.core.InfiniteRepeatableSpec", "androidx.compose.animation.core.LinearEasing",
            "androidx.compose.animation.core.TweenSpec", "androidx.compose.animation.core.infiniteRepeatable",
            "androidx.compose.animation.core.tween", "androidx.compose.foundation.shape.RoundedCornerShape",
            "androidx.compose.material3.ColorScheme", "androidx.compose.material3.Shapes", "androidx.compose.material3.Typography",
            "androidx.compose.material3.darkColorScheme", "androidx.compose.material3.lightColorScheme",
            "androidx.compose.runtime.Immutable", "androidx.compose.ui.graphics.Color", "androidx.compose.ui.text.TextStyle",
            "androidx.compose.ui.text.font.FontWeight", "androidx.compose.ui.text.style.LineHeightStyle",
            "androidx.compose.ui.unit.Dp", "androidx.compose.ui.unit.dp", "androidx.compose.ui.unit.sp"]],
        "",
    ]
    for scheme, roles in SCHEMES.items():
        builder = "darkColorScheme" if scheme.startswith("dark") else "lightColorScheme"
        out.append(f"internal val {camel(scheme)}Colors: ColorScheme = {builder}(")
        out += [f"    {camel(role)} = Color({argb(value)})," for role, value in roles.items()]
        out.append(")\n")
    out.append(holder("StriveMaterials", "Glass: a translucent fill, its edge and its shadow colour.",
                      [(f, "Color", "Color.Unspecified") for f in ["regular", "thick", "edge", "shadow"]]) + "\n")
    for scheme, m in MATERIALS.items():
        shadow = re.search(r"rgb\(.*\)", m["shadow"]).group(0)
        values = ", ".join(f"{k} = Color({argb(v)})" for k, v in [("regular", m["regular"]), ("thick", m["thick"]),
                                                                  ("edge", m["edge"]), ("shadow", shadow)])
        out.append(f"internal val {camel(scheme)}Materials = StriveMaterials({values})")
    out.append("")
    out.append(holder("StriveAccents", "What a set or a superset is: failure, drop and superset. Never for what you can tap.",
                      [(camel(k), "Color", "Color.Unspecified") for k in ACCENTS["light"]]) + "\n")
    for scheme, a in ACCENTS.items():
        out.append(f"internal val {camel(scheme)}Accents = StriveAccents(" + ", ".join(f"{camel(k)} = Color({argb(v)})" for k, v in a.items()) + ")")
    out.append("")
    out.append(holder("StriveMoments", "Where something is won: an accent's edge and icon, its -text and the -wash a tint mixes from; tint 0 means no wash.",
                      [(camel(k), "Color", "Color.Unspecified") for k in MOMENTS["light"]] + [("tint", "Float", "0f"), ("edge", "Dp", "0.dp")]) + "\n")
    for scheme, m in MOMENTS.items():
        values = [f"{camel(k)} = Color({argb(v)})" for k, v in m.items()]
        values += [f"tint = {float(MOMENT_TINT[scheme].removesuffix('%')) / 100:g}f", f"edge = {dp(MOMENT_EDGE[scheme])}"]
        out.append(f"internal val {camel(scheme)}Moments = StriveMoments(" + ", ".join(values) + ")")
    out.append("")
    out.append(holder("StriveRoles", "Design 1's roles: the next set's row, a run's route and the always-dark Dynamic Island's accents.",
                      [(camel(k), "Color", "Color.Unspecified") for k in ROLES["light"]]) + "\n")
    for scheme, r in ROLES.items():
        out.append(f"internal val {camel(scheme)}Roles = StriveRoles(" + ", ".join(f"{camel(k)} = Color({argb(v)})" for k, v in r.items()) + ")")
    out += ["", f"internal val MaterialBlur: Dp = {dp(BLUR)}",
            f"internal val MaterialShadowOffsetY: Dp = {dp(shadow_y)}", f"internal val MaterialShadowRadius: Dp = {dp(shadow_radius)}", ""]
    # Before the roles: a top-level value is initialised in file order, and on iOS the roles read the table.
    out += ["/** San Francisco's tracking per point size, in 1/2048 em. */",
            "internal val AppleTracking = mapOf(" + ", ".join(f"{size}f to {units}" for size, units in TRACKING.items()) + ")", "",
            "// Numbers use tabular figures (strive#15, Q5); tnum changes digits only. The line box is CSS's: half the leading above the first",
            "// line and half below the last.",
            'private fun role(weight: Int, size: Int, line: Int) = TextStyle(fontWeight = FontWeight(weight), fontFeatureSettings = "tnum",',
            "    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)).sized(size.sp, line.sp)", "",
            "internal val StriveTypography = Typography("]
    out += [f"    {camel(r)} = role({w}, {s}, {h})," for r, (w, s, h) in TYPE.items()]
    out.append(")\n")
    # large-increased stays out of Shapes(...), so this file fills no Material slot newer than these five.
    shapes = {k: v for k, v in SHAPE.items() if k not in ("full", "large-increased")}
    out.append("internal val StriveShapes = Shapes(")
    out += [f"    {camel(k)} = RoundedCornerShape({dp(v)})," for k, v in shapes.items()]
    out += [")", "", "/** `full`: a pill, whatever the height. */", "internal val ShapeFull = RoundedCornerShape(percent = 50)", "",
            "/** `large-increased`: the workout's cards and `.card.xl`. */",
            f"internal val ShapeLargeIncreased = RoundedCornerShape({dp(SHAPE['large-increased'])})", ""]
    out.append(holder("Spacing", "The spacing scale in dp, `s16` for 16.", [(f"s{n}", "Dp", dp(n)) for n in SPACE]) + "\n")
    out.append(holder("Sizes", "Tap area, icon and the rest timer's ring.", [(camel(k), "Dp", dp(v)) for k, v in SIZE.items()]) + "\n")
    out.append(holder("Borders", "A list's hairline and a focused field's ring.", [(camel(k), "Dp", dp(v)) for k, v in BORDER.items()]) + "\n")
    out.append(holder("States", "Press, disabled, scrim and veil as fractions.", [(camel(k), "Float", f"{float(v):g}f") for k, v in STATE.items()]) + "\n")
    out.append("/** Durations and curves from the token file; whether to animate at all is the component's call, see reduceMotion. */")
    out.append("internal object Motion {")
    out += [motion(k, v) for k, v in MOTION.items()]
    out.append("}")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    assert all(len(roles) == 48 for roles in SCHEMES.values()), {n: len(r) for n, r in SCHEMES.items()}
    assert all(roles.keys() == SCHEMES["light"].keys() for roles in SCHEMES.values()), "every scheme needs the same roles"
    assert ACCENTS.keys() == SCHEMES.keys() and all(a.keys() == ACCENTS["light"].keys() for a in ACCENTS.values()), "every scheme needs the same accents"
    assert MOMENTS.keys() == MOMENT_TINT.keys() == MOMENT_EDGE.keys() == SCHEMES.keys(), "every scheme needs its moments"
    assert all(m.keys() == MOMENTS["light"].keys() for m in MOMENTS.values()), "every scheme needs the same moments"
    assert ROLES.keys() == SCHEMES.keys() and all(r.keys() == ROLES["light"].keys() for r in ROLES.values()), "every scheme needs the same roles"
    assert ROLES["dark"]["state-next-row"] == "rgb(64 200 189 / .12)", "design 1's tokens.css writes the dark next row so"
    assert all(size in TRACKING for _, size, _ in TYPE.values()), "every type size needs its tracking"
    assert argb("rgb(255 255 255 / .62)") == "0x9EFFFFFF" and argb("#08736c") == "0xFF08736C"
    assert easing("cubic-bezier(.3, 1.4, .5, 1)") == "CubicBezierEasing(.3f, 1.4f, .5f, 1f)"
    problems = failures()
    if problems:
        raise SystemExit("Contrast fails, tokens.css not written:\n" + "\n".join(problems))
    here = Path(__file__).parent
    (here / "tokens.css").write_text(css())
    pairs = [{"fg": fg, "bg": bg, "kind": kind, "ratio": {n: round(contrast(colours(n)[fg], colours(n)[bg]), 2) for n in SCHEMES}}
             for kind, group in [("text", PAIRS + ACCENT_PAIRS + MOMENT_PAIRS), ("non-text", NON_TEXT)] for fg, bg in group]
    moments = {s: {**m, "tint": MOMENT_TINT[s], "edge": MOMENT_EDGE[s]} for s, m in MOMENTS.items()}
    data = {"schemes": SCHEMES, "materials": MATERIALS, "accents": ACCENTS, "moments": moments, "roles": ROLES, "type": TYPE, "space": SPACE, "shape": SHAPE,
            "size": SIZE, "border": BORDER, "state": STATE, "motion": MOTION, "pairs": pairs}
    (here / "tokens.json").write_text(json.dumps(data, indent=1) + "\n")
    KOTLIN.parent.mkdir(parents=True, exist_ok=True)
    KOTLIN.write_text(kotlin())
    print(f"{len(pairs)} pairs pass in {len(SCHEMES)} schemes; wrote tokens.css, tokens.json and Tokens.kt")
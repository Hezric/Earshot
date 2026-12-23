"""Self-contained tests for the HeadphoneBadge Bluetooth form-factor catalog.

Run: uv run --offline --no-project python test_catalog.py
"""
from __future__ import annotations

import json
import re
import sys
import time
import unittest
from collections import Counter
from pathlib import Path

HERE = Path(__file__).resolve().parent
COMPACT_PATH = HERE / "res/raw/headphone_catalog.json"
MIN_BYTES = 5 * 1024
MAX_BYTES = 18 * 1024
MAX_AVG_MS = 1.0
REQUIRED_CATEGORIES = ("tws", "overear", "openear", "neckband", "speaker", "car", "generic")


COMPACT_BYTES = COMPACT_PATH.read_bytes()
DATA = json.loads(COMPACT_BYTES)

# Exercise the actual family patterns without storing a device name in a fixture.
def sample(rule_id, suffix=""):
    pattern = next(rule["pattern"] for rule in DATA["rules"] if rule["id"] == rule_id)
    literal = pattern.split("\\")[0] + suffix if suffix else pattern.replace(r"\s*", "")
    return "Lab " + re.sub(r"\[(.)\]", r"\1", literal) + " Demo"


# ── real-world broadcast-style names (expected category) ─────────────────────
CASES: list[tuple[str, str]] = [
    # ── TWS ──
    ("AirPods", "tws"),
    ("AirPods Pro", "tws"),
    ("LE_AirPods Pro", "tws"),
    ("Alex 的 AirPods Pro", "tws"),
    ("AirPods Pro - Find My", "tws"),
    ("AirPods 4", "tws"),
    ("AirPods 5", "tws"),
    ("AirPods Pro 3", "tws"),
    ("AirPods Pro (2nd generation)", "tws"),
    ("Galaxy Buds2 Pro", "tws"),
    ("Galaxy Buds FE", "tws"),
    ("Galaxy Buds Live", "tws"),
    ("Galaxy Buds3 Pro", "tws"),
    ("Galaxy Buds4 Pro", "tws"),
    ("Samsung Galaxy Buds3", "tws"),
    ("WF-1000XM5", "tws"),
    ("LE_WF-1000XM5", "tws"),
    ("WF-1000XM6", "tws"),
    ("WF-1000XM3", "tws"),
    ("WF-C700N", "tws"),
    ("WF-C710N", "tws"),
    ("Sony WF-C510", "tws"),
    ("WF-SP800N", "tws"),
    ("WF-XB700", "tws"),
    ("Sony LinkBuds S", "tws"),
    ("LE_LinkBuds S", "tws"),
    ("Sony LinkBuds Fit", "tws"),
    ("Bose QuietComfort Earbuds II", "tws"),
    ("Bose QC Earbuds II", "tws"),
    ("Bose QuietComfort Ultra Earbuds", "tws"),
    ("Bose QC Ultra Earbuds", "tws"),
    ("Bose Sport Earbuds", "tws"),
    ("Bose SoundSport Free", "tws"),
    ("MOMENTUM True Wireless 4", "tws"),
    ("Sennheiser Momentum True Wireless 3", "tws"),
    ("Sennheiser CX Plus True Wireless", "tws"),
    ("Sennheiser CX 400BT", "tws"),
    ("Sennheiser CX 500BT", "tws"),
    ("Sennheiser Accentum True Wireless", "tws"),
    (sample("tws_series_compact"), "tws"),
    ("Luna Earbuds LE", "tws"),
    ("Alto TWS", "tws"),
    (sample("tws_series", " Air"), "tws"),
    ("Orbit Earbuds", "tws"),
    ("Aurora TWS", "tws"),
    ("OnePlus Buds Pro 3", "tws"),
    ("OnePlus Buds 4", "tws"),
    ("OnePlus Nord Buds 3 Pro", "tws"),
    ("Nord Buds 3", "tws"),
    ("HUAWEI FreeBuds Pro 4", "tws"),
    ("HUAWEI FreeBuds 6i", "tws"),
    ("Huawei FreeBuds SE 2", "tws"),
    ("Xiaomi Buds 5 Pro", "tws"),
    ("Xiaomi Buds 6", "tws"),
    ("Redmi Buds 6 Pro", "tws"),
    ("Redmi Buds 6 Active", "tws"),
    ("Nothing Ear (a)", "tws"),
    ("Nothing Ear (3)", "tws"),
    ("Nothing Ear (note)", "tws"),
    ("Nothing Ear", "tws"),
    ("CMF Buds Pro 2", "tws"),
    ("CMF Buds 2 Plus", "tws"),
    ("CMF Buds 2a", "tws"),
    ("Beats Fit Pro", "tws"),
    ("Beats Powerbeats Pro 2", "tws"),
    ("Powerbeats Pro", "tws"),
    ("Powerbeats Fit", "tws"),
    ("Beats Studio Buds +", "tws"),
    ("Beats Studio Buds", "tws"),
    ("Beats Solo Buds", "tws"),
    ("LE_Beats Solo Buds", "tws"),
    ("Technics EAH-AZ80", "tws"),
    ("EAH-AZ100", "tws"),
    ("Technics EAH-AZ60M2", "tws"),
    ("Soundcore Liberty 4 NC", "tws"),
    ("soundcore Liberty 5 Pro Max", "tws"),
    ("Soundcore Liberty Buds 2", "tws"),
    ("Soundcore Space A40", "tws"),
    ("Soundcore Life P3", "tws"),
    ("Soundcore Life P2 Mini", "tws"),
    ("Soundcore P40i", "tws"),
    ("Soundcore R50i NC", "tws"),
    ("Soundcore A20i", "tws"),
    ("Soundcore V30i", "tws"),
    ("Soundcore Sport X20", "tws"),
    ("Soundcore Sleep A20", "tws"),
    ("Jabra Elite 85t", "tws"),
    ("Jabra Elite 7 Pro", "tws"),
    ("Jabra Elite 8 Active Gen 2", "tws"),
    ("Jabra Elite 10 Gen 2", "tws"),
    ("Jabra Elite Active 75t", "tws"),
    ("Jabra Elite 4 Active", "tws"),
    ("Beoplay EX", "tws"),
    ("B&O Beoplay EQ", "tws"),
    ("Beoplay Eleven", "tws"),
    ("Beoplay E8 Sport", "tws"),
    ("B&W Pi7 S2", "tws"),
    ("Bowers & Wilkins Pi8", "tws"),
    ("Pi5 S2", "tws"),
    ("B&W Pi6", "tws"),
    ("Pixel Buds Pro", "tws"),
    ("Google Pixel Buds Pro 2", "tws"),
    ("Pixel Buds 2a", "tws"),
    ("vivo TWS 4", "tws"),
    ("vivo TWS 3 Pro", "tws"),
    ("iQOO TWS 2", "tws"),
    ("iQOO TWS Air2", "tws"),
    ("HONOR Earbuds 3 Pro", "tws"),
    ("HONOR Earbuds X6", "tws"),
    ("Honor Earbuds 2 SE", "tws"),
    ("Edifier NeoBuds Pro 2", "tws"),
    ("Edifier Lolli Pro 2", "tws"),
    ("Edifier W240TN", "tws"),
    ("Moondrop Space Travel", "tws"),
    ("Moondrop Robin", "tws"),
    ("Moondrop Golden Ages", "tws"),
    ("Moondrop Ultrasonic", "tws"),
    ("水月雨 Space Travel", "tws"),
    ("ATH-TWX9", "tws"),
    ("Audio-Technica ATH-TWX7", "tws"),
    ("ATH-CKS50TW2", "tws"),
    ("ATH-CKS30TW+", "tws"),
    ("final ZE3000", "tws"),
    ("final ZE8000 MK2", "tws"),
    ("ZE3000", "tws"),
    ("Devialet Gemini II", "tws"),
    ("Devialet Gemini", "tws"),
    ("Marshall Motif II A.N.C.", "tws"),
    ("Marshall Minor IV", "tws"),
    ("JBL Tour Pro 3", "tws"),
    ("JBL Tour Pro 2", "tws"),
    ("JBL Live Pro 2", "tws"),
    ("JBL Live Beam 3", "tws"),
    ("JBL Tune Buds 2", "tws"),
    ("JBL Tune Flex", "tws"),
    ("JBL Wave Buds 2", "tws"),
    ("JBL Wave Beam", "tws"),
    ("JBL Wave 300TWS", "tws"),
    ("JBL Endurance Peak 3", "tws"),
    ("JBL Reflect Flow Pro", "tws"),
    ("JBL Vibe Buds", "tws"),
    ("Denon PerL Pro", "tws"),
    ("Denon PerL", "tws"),
    ("Noble FoKus Triumph", "tws"),
    ("FoKus Rex5", "tws"),
    ("Realme Buds Air 6 Pro", "tws"),
    ("Realme Buds T300", "tws"),
    ("QCY T13 ANC", "tws"),
    ("QCY HT05", "tws"),
    ("QCY AilyBuds Pro+", "tws"),
    ("QCY AilyPods", "tws"),
    ("QCY MeloBuds ANC", "tws"),
    ("Baseus Bowie EZ10", "tws"),
    ("Baseus Bowie WM02", "tws"),
    ("Cambridge Audio Melomania M100", "tws"),
    # ── over-ear ──
    ("AirPods Max", "overear"),
    ("AirPods Max 2", "overear"),
    ("LE_AirPods Max", "overear"),
    ("HUAWEI FreeBuds Studio", "overear"),
    ("Nothing Headphone (1)", "overear"),
    ("Nothing Headphone (a)", "overear"),
    ("Nothing Headphone (1) Pro", "overear"),
    ("QCY H3", "overear"),
    ("QCY H4", "overear"),
    ("Jabra Elite 85h", "overear"),
    ("Jabra Elite 45h", "overear"),
    ("WH-1000XM5", "overear"),
    ("LE_WH-1000XM5", "overear"),
    ("Sony WH-1000XM6", "overear"),
    ("WH-1000XM4", "overear"),
    ("Sony WH-CH720N", "overear"),
    ("WH-XB910N", "overear"),
    ("Sony ULT WEAR", "overear"),
    ("WH-ULT900N", "overear"),
    ("Bose QuietComfort Ultra Headphones", "overear"),
    ("Bose QC35 II", "overear"),
    ("Bose QC45", "overear"),
    ("Bose QuietComfort SE", "overear"),
    ("Bose QuietComfort Headphones", "overear"),
    ("Bose QC Ultra Headphones", "overear"),
    ("Bose Headphones 700", "overear"),
    ("Bose NC 700", "overear"),
    ("MOMENTUM 4 Wireless", "overear"),
    ("Sennheiser Momentum 4", "overear"),
    ("MOMENTUM 3", "overear"),
    ("Sennheiser Accentum Plus", "overear"),
    ("Sennheiser Accentum Wireless", "overear"),
    ("Sennheiser HD 450BT", "overear"),
    ("HD 350BT", "overear"),
    ("Beats Studio Pro", "overear"),
    ("Beats Studio3 Wireless", "overear"),
    ("Beats Solo4", "overear"),
    ("Beats Solo3 Wireless", "overear"),
    ("Beats Solo Pro", "overear"),
    ("B&W Px7 S2", "overear"),
    ("Bowers & Wilkins Px8", "overear"),
    ("Px7 S2e", "overear"),
    ("Beoplay HX", "overear"),
    ("Beoplay H95", "overear"),
    ("Beoplay H100", "overear"),
    ("Beoplay Portal", "overear"),
    ("Marshall Major V", "overear"),
    ("Marshall Major IV", "overear"),
    ("Marshall Monitor III A.N.C.", "overear"),
    ("Marshall Mid A.N.C.", "overear"),
    ("ATH-M50xBT2", "overear"),
    ("Audio-Technica ATH-M20xBT", "overear"),
    ("ATH-S300BT", "overear"),
    ("Soundcore Space One", "overear"),
    ("Soundcore Space Q45", "overear"),
    ("Soundcore Space One Pro", "overear"),
    ("Soundcore Space 2 Pro", "overear"),
    ("Soundcore Life Q35", "overear"),
    ("Soundcore Life Q30", "overear"),
    ("Soundcore Life Q20", "overear"),
    ("Edifier W820NB", "overear"),
    ("Edifier WH950NB", "overear"),
    ("Edifier Stax Spirit S3", "overear"),
    ("Edifier W830NB", "overear"),
    ("JBL Tour One M2", "overear"),
    ("JBL Live 770NC", "overear"),
    ("JBL Live 670NC", "overear"),
    ("JBL Tune 770NC", "overear"),
    ("JBL Tune 670NC", "overear"),
    ("JBL Tune 720BT", "overear"),
    ("JBL Tune 520BT", "overear"),
    ("Dyson Zone", "overear"),
    ("Dyson OnTrac", "overear"),
    ("Sonos Ace", "overear"),
    ("Cambridge Audio Melomania P100", "overear"),
    ("Shure AONIC 50", "overear"),
    ("Shure AONIC 50 Gen 2", "overear"),
    ("Focal Bathys", "overear"),
    ("Beyerdynamic Aventho 300", "overear"),
    ("Aventho Wireless", "overear"),
    ("Amiron Wireless", "overear"),
    ("Technics EAH-A800", "overear"),
    ("AKG N700NC M2", "overear"),
    ("AKG Y600NC", "overear"),
    ("Xiaomi Headphones", "overear"),
    ("Xiaomi Over-Ear Headphones", "overear"),
    ("CMF Headphone Pro", "overear"),
    # ── open-ear ──
    ("Bose Ultra Open Earbuds", "openear"),
    ("Bose Sport Open Earbuds", "openear"),
    ("Sony LinkBuds Open", "openear"),
    ("Sony LinkBuds", "openear"),
    ("Nothing Ear (open)", "openear"),
    ("HONOR Earbuds Open", "openear"),
    ("Baseus Bowie MC1", "openear"),
    ("Baseus MC1", "openear"),
    ("Shokz OpenRun Pro 2", "openear"),
    ("AfterShokz Aeropex", "openear"),
    ("OpenRun Pro by Shokz", "openear"),
    ("韶音 OpenRun Pro", "openear"),
    ("OpenFit 2", "openear"),
    ("OpenSwim Pro", "openear"),
    ("Orbit OpenMeet", "openear"),
    ("OpenMove", "openear"),
    ("OpenDots ONE", "openear"),
    ("OpenPro", "openear"),
    ("HUAWEI FreeClip", "openear"),
    ("HUAWEI FreeClip 2", "openear"),
    ("HUAWEI FreeArc", "openear"),
    ("Cleer ARC II", "openear"),
    ("Cleer ARC 3", "openear"),
    ("Cleer ARC 5", "openear"),
    ("Soundcore AeroFit Pro", "openear"),
    ("Soundcore AeroFit 2", "openear"),
    ("Soundcore AeroClip", "openear"),
    ("Soundcore AeroClip 2", "openear"),
    ("Soundcore C30i", "openear"),
    ("Soundcore C40i", "openear"),
    ("Xiaomi OpenWear Stereo", "openear"),
    ("Baseus Eli Sport 1", "openear"),
    ("Oladance OWS Pro", "openear"),
    ("Oladance OWS 2", "openear"),
    ("JBL Soundgear Sense", "openear"),
    ("nwm MB10", "openear"),
    ("nwm ONE", "openear"),
    ("Mojawa Run Plus", "openear"),
    ("墨觉 Run Plus", "openear"),
    ("Sony Float Run", "openear"),
    ("CMF Clip Pro", "openear"),
    (sample("open_series_clip", " Clip"), "openear"),
    ("Edifier Comfo Clip", "openear"),
    ("Comfo Fit 2", "openear"),
    # ── neckband ──
    (sample("neck_series_m32_m33", " M32"), "neckband"),
    (sample("neck_series_m32_m33", " M33"), "neckband"),
    ("Beats Flex", "neckband"),
    ("Realme Buds Wireless 3", "neckband"),
    ("JBL Tune 125BT", "neckband"),
    ("JBL Tune 215BT", "neckband"),
    ("JBL Live 220BT", "neckband"),
    ("Jabra Elite 25e", "neckband"),
    ("Sony WI-1000X", "neckband"),
    ("WI-1000XM2", "neckband"),
    ("WI-C100", "neckband"),
    ("Sony WI-C310", "neckband"),
    ("WI-SP510", "neckband"),
    ("WI-XB400", "neckband"),
    (sample("neck_series_q1", " Q1"), "neckband"),
    ("OnePlus Bullets Wireless Z2", "neckband"),
    ("OnePlus Bullets Wireless 2", "neckband"),
    ("Bullets Wireless Z", "neckband"),
    ("HUAWEI FreeLace Pro 2", "neckband"),
    ("Huawei FreeLace", "neckband"),
    ("FreeLace Pro", "neckband"),
    ("BeatsX", "neckband"),
    ("BeatsX By Dr. Dre", "neckband"),
    ("Sennheiser CX 150BT", "neckband"),
    ("Sennheiser IE 100 PRO BT", "neckband"),
    ("Bose QuietControl 30", "neckband"),
    ("Bose QC30", "neckband"),
    ("Xiaomi Neckband", "neckband"),
    ("Xiaomi Neckband Bluetooth Earphones", "neckband"),
    ("Edifier W280NB", "neckband"),
    ("Edifier W200BT", "neckband"),
    ("CMF Neckband Pro", "neckband"),
    # ── speaker / car audio ──
    ("Sony LinkBuds Speaker", "speaker"),
    ("JBL Flip 6", "speaker"),
    ("JBL Charge 5", "speaker"),
    ("JBL Go 4", "speaker"),
    ("JBL Clip 5", "speaker"),
    ("JBL Pulse 5", "speaker"),
    ("JBL Xtreme 4", "speaker"),
    ("JBL Boombox 3", "speaker"),
    ("JBL PartyBox 310", "speaker"),
    ("JBL Authentics 500", "speaker"),
    ("JBL Bar 1000", "speaker"),
    ("JBL Tuner 2", "speaker"),
    ("JBL Horizon 2", "speaker"),
    ("JBL Wind 3", "speaker"),
    ("JBL JR 310", "speaker"),
    ("JBL Control 25", "speaker"),
    ("JBL Stage 2", "speaker"),
    ("Marshall Emberton II", "speaker"),
    ("Marshall Willen", "speaker"),
    ("Marshall Acton III", "speaker"),
    ("Marshall Stanmore III", "speaker"),
    ("Marshall Woburn III", "speaker"),
    ("Marshall Kilburn II", "speaker"),
    ("Marshall Middleton", "speaker"),
    ("Marshall Tufton", "speaker"),
    ("Marshall Stockwell II", "speaker"),
    ("Marshall Hanoi", "speaker"),
    ("Marshall Uxbridge", "speaker"),
    ("Bose SoundLink Flex", "speaker"),
    ("Bose SoundLink Max", "speaker"),
    ("Bose SoundLink Revolve+", "speaker"),
    ("Bose SoundTouch 20", "speaker"),
    ("Bose Portable Smart Speaker", "speaker"),
    ("Bose Home Speaker 500", "speaker"),
    ("SRS-XB33", "speaker"),
    ("Sony SRS-XG300", "speaker"),
    ("Sony SRS-ULT70", "speaker"),
    ("Sony ULT FIELD 1", "speaker"),
    ("Beosound A1 2nd Gen", "speaker"),
    ("Beosound Explore", "speaker"),
    ("Beolit 20", "speaker"),
    ("Beoplay A1", "speaker"),
    ("Beoplay P2", "speaker"),
    ("Harman Kardon Aura Studio 4", "speaker"),
    ("Harman Kardon Onyx Studio 8", "speaker"),
    ("Harman Kardon Go + Play 3", "speaker"),
    ("Harman Kardon Go+Play", "speaker"),
    ("Soundcore Motion 300", "speaker"),
    ("Soundcore Motion X600", "speaker"),
    ("Soundcore Boom 2", "speaker"),
    ("Soundcore Motion Boom Plus", "speaker"),
    ("Soundcore Rave Neo 2", "speaker"),
    ("Sonos Roam", "speaker"),
    ("Sonos Move 2", "speaker"),
    ("Sonos Era 300", "speaker"),
    ("Sonos One", "speaker"),
    ("Sonos Beam", "speaker"),
    ("Sonos Arc", "speaker"),
    ("Sonos Ray", "speaker"),
    ("Sonos Sub", "speaker"),
    ("Sonos Play:5", "speaker"),
    ("Sonos Five", "speaker"),
    ("Sonos Portable", "speaker"),
    ("HomePod mini", "speaker"),
    ("HomePod", "speaker"),
    ("小爱音箱 Pro", "speaker"),
    ("Xiaomi Sound Pro", "speaker"),
    ("Xiaomi Sound Move", "speaker"),
    ("HUAWEI Sound X", "speaker"),
    ("HUAWEI Sound Joy", "speaker"),
    ("Xiaomi Smart Speaker", "speaker"),
    ("CMF Speaker S", "speaker"),
    ("CMF Speaker M", "speaker"),
    ("Beats Pill", "speaker"),
    ("Beats Pill+", "speaker"),
    ("Apple CarPlay", "car"),
    ("HandsFreeLink", "car"),
    ("Uconnect 5", "car"),
    ("SYNC 3", "car"),
    ("Ford SYNC", "car"),
    ("MyLink", "car"),
    ("BMW 520i", "car"),
    ("Tesla Model 3", "car"),
    ("BYD Seal", "car"),
    ("Car Audio", "car"),
    ("车载蓝牙", "car"),
    ("BMW 320", "car"),
    ("Tesla Model Y", "car"),
    ("BYD Han", "car"),
    ("CarPlay", "car"),
    ("车载音乐", "car"),
    ("Honda HandsFreeLink", "car"),
    ("CHEVY MyLink", "car"),
    ("SYNC 4", "car"),
    ("Uconnect 4", "car"),
    ("Car Audio Pro", "car"),
    # ── generic priority-300 fallbacks ──
    ("Portable Bluetooth Speaker", "speaker"),
    ("Living Room Soundbar", "speaker"),
    ("Bedroom Speaker", "speaker"),
    ("小音箱", "speaker"),
    ("客厅音响", "speaker"),
    ("Open-Ear Earbuds", "openear"),
    ("Wireless Open Ear Headphones", "openear"),
    ("Bone Conduction Headphones", "openear"),
    ("Air Conduction Earphones", "openear"),
    ("耳夹式蓝牙耳机", "openear"),
    ("骨传导耳机", "openear"),
    ("开放式耳机", "openear"),
    ("Bluetooth Neckband", "neckband"),
    ("Wireless Neck-band Headphones", "neckband"),
    ("挂脖耳机", "neckband"),
    ("颈挂式蓝牙耳机", "neckband"),
    ("Wireless Headphones", "overear"),
    ("Over-Ear Bluetooth Headphones", "overear"),
    ("On-Ear Headphones", "overear"),
    ("头戴式蓝牙耳机", "overear"),
    ("大耳耳机", "overear"),
    ("压耳式耳机", "overear"),
    ("Wireless Earbuds", "tws"),
    ("True Wireless Earbuds", "tws"),
    ("Bluetooth Earbud", "tws"),
    ("TWS Earphones", "tws"),
    ("入耳式蓝牙耳机", "tws"),
    ("真无线耳机", "tws"),
]

RENAME_VARIANTS: list[tuple[str, str]] = [
    ("LE_WH-1000XM5", "overear"),
    ("LE_AirPods Pro", "tws"),
    ("Luna Earbuds LE", "tws"),
    ("Alex 的 AirPods Pro", "tws"),
    ("AirPods Pro - Find My", "tws"),
    ("王五的 Sony WH-1000XM5", "overear"),
    ("LE_LinkBuds S", "tws"),
    ("LE_Beats Solo Buds", "tws"),
    ("John's Galaxy Buds3 Pro", "tws"),
    ("会议室 JBL Flip 6", "speaker"),
    ("LE_FreeBuds", "tws"),
]

MIXED_CASE: list[tuple[str, str]] = [
    ("aIrPoDs pRo", "tws"),
    ("lE_wH-1000xM5", "overear"),
    ("sOnY lInKbUdS s", "tws"),
    ("nOtHiNg EaR (OpEn)", "openear"),
    ("hOnOr EaRbUdS oPeN", "openear"),
    ("xIaOmI oPeNwEaR sTeReO", "openear"),
    ("bOsE qUiEtCoMfOrT uLtRa EaRbUdS", "tws"),
    ("mArShAlL mId A.n.C.", "overear"),
    ("mArShAlL mIdDlEtOn", "speaker"),
    ("jBl TuNe 125bT", "neckband"),
    ("qCy H3", "overear"),
    ("sRs-Xb33", "speaker"),
    ("sYnC 3", "car"),
    ("小爱音箱 pRo", "speaker"),
]

UNKNOWN_NAMES: list[str] = [
    "Random Device 12345",
    "DESKTOP-ABC123",
    "Mi Band 8",
    "Logitech MX Master 3S",
    "Samsung TV",
    "Kitchen Scale",
    "JBL Synchros S700",  # 'sync' must stay token-bounded: must not match car SYNC
    "Unknown Bluetooth Device",
    "Bluetooth Mouse",
    "Xbox Wireless Controller",
    "Pixel 8 Pro",
    "LE_Unknown Accessory",
]

BLANK_INPUTS: list[str | None] = [None, "", "   ", "\t\n"]

# ── Python mirror of the Android/Kotlin pseudocode in catalog.match ─────────
def compile_rules(catalog: dict) -> list[tuple[object, re.Pattern[str]]]:
    # Stable ascending priority sort; original array order breaks ties.
    ordered = sorted(catalog["rules"], key=lambda r: r["priority"])
    return [(rule, re.compile(rule["pattern"], re.IGNORECASE)) for rule in ordered]


COMPILED = compile_rules(DATA)
PERF_RESULTS: dict[str, float] = {}


def classify_with_rule(name: str | None) -> tuple[str | None, str | None]:
    if name is None or not name.strip():
        return None, None
    for rule, regex in COMPILED:
        if regex.search(name):
            return rule["category"], rule["id"]
    return None, None


def classify(name: str | None) -> str | None:
    return classify_with_rule(name)[0]


class CatalogSchemaTests(unittest.TestCase):
    def test_compact_size_and_single_line(self) -> None:
        size = len(COMPACT_BYTES)
        self.assertGreaterEqual(size, MIN_BYTES, f"compact too small: {size} bytes")
        self.assertLessEqual(size, MAX_BYTES, f"compact too large: {size} bytes")
        self.assertNotIn(b"\r", COMPACT_BYTES)
        self.assertNotIn(b"\n", COMPACT_BYTES)
        self.assertEqual(COMPACT_BYTES[:1], b"{")
        self.assertEqual(COMPACT_BYTES[-1:], b"}")

    def test_compact_canonical(self) -> None:
        canonical = json.dumps(DATA, ensure_ascii=False, separators=(",", ":"))
        self.assertEqual(COMPACT_BYTES.decode("utf-8"), canonical)

    def test_top_level_and_metadata(self) -> None:
        self.assertEqual(DATA["schema_version"], 1)
        self.assertIsInstance(DATA["name"], str)
        self.assertTrue(DATA["name"].strip())
        match = DATA["match"]
        self.assertIs(match["case_insensitive"], True)
        self.assertIsNone(match["fallback"])
        self.assertIsInstance(match["priority_order"], str)
        self.assertIsInstance(match["input"], str)
        self.assertIsInstance(match["regex_dialect"], str)
        pseudocode = match["pseudocode"]
        self.assertIsInstance(pseudocode, list)
        self.assertGreaterEqual(len(pseudocode), 6)
        self.assertTrue(all(isinstance(line, str) and line for line in pseudocode))
        joined = "\n".join(pseudocode)
        self.assertIn("containsMatchIn", joined)
        self.assertIn("IGNORE_CASE", joined)
        self.assertIn("priority", joined)

    def test_categories_metadata(self) -> None:
        cats = DATA["categories"]
        self.assertEqual(set(cats), set(REQUIRED_CATEGORIES))
        self.assertEqual(tuple(cats), REQUIRED_CATEGORIES)
        for key, meta in cats.items():
            self.assertEqual(set(meta), {"zh", "en", "icon"})
            for field in ("zh", "en", "icon"):
                self.assertIsInstance(meta[field], str)
                self.assertTrue(meta[field].strip())
            self.assertEqual(meta["icon"], key)
            self.assertRegex(meta["zh"], r"[\u4e00-\u9fff]")  # Chinese display label

    def test_priority_tiers_and_order(self) -> None:
        self.assertEqual(set(DATA["priority_tiers"]), {"100", "200", "300"})
        rules = DATA["rules"]
        priorities = [r["priority"] for r in rules]
        self.assertEqual(set(priorities), {100, 200, 300})
        self.assertEqual(priorities, sorted(priorities))
        for tier in (100, 200, 300):
            self.assertTrue(any(p == tier for p in priorities), f"empty tier {tier}")

    def test_rule_fields_and_uniqueness(self) -> None:
        rules = DATA["rules"]
        self.assertGreaterEqual(len(rules), 100)
        ids = [r["id"] for r in rules]
        self.assertEqual(len(ids), len(set(ids)), "duplicate rule id")
        patterns = [r["pattern"] for r in rules]
        self.assertEqual(len(patterns), len(set(patterns)), "duplicate pattern")
        signatures = [(r["priority"], r["category"], r["pattern"]) for r in rules]
        self.assertEqual(len(signatures), len(set(signatures)), "duplicate rule")
        for rule in rules:
            self.assertEqual(set(rule), {"id", "priority", "category", "pattern"})
            self.assertRegex(rule["id"], r"^[a-z0-9_]+$")
            self.assertIn(rule["category"], DATA["categories"])
            self.assertIn(rule["priority"], (100, 200, 300))
            pattern = rule["pattern"]
            self.assertIsInstance(pattern, str)
            self.assertTrue(pattern)
            self.assertEqual(pattern, pattern.strip())
            self.assertEqual(pattern, pattern.lower(), "patterns should be lowercase")
            self.assertLessEqual(len(pattern), 220)
            self.assertNotIn("\n", pattern)

    def test_regex_dialect_common_subset_and_compile(self) -> None:
        forbidden_literals = (
            "(?=", "(?!", "(?<=", "(?<!", "(?P", "(?>", "(?(", "(?|",
            "\\p{", "\\P{", "\\k<", "\\g<", "\\A", "\\Z",
        )
        for rule in DATA["rules"]:
            pattern = rule["pattern"]
            for token in forbidden_literals:
                self.assertNotIn(token, pattern, f"{rule['id']}: {token}")
            self.assertIsNone(
                re.search(r"\\[1-9]", pattern),
                f"{rule['id']}: backreference is not in the basic subset",
            )
            # No unescaped possessive quantifiers (*+, ++, ?+, {n,m}+).
            self.assertIsNone(
                re.search(r"(?<!\\)(?:[*+?]|\{\d+(?:,\d*)?\})\+", pattern),
                f"{rule['id']}: possessive quantifier is not in the basic subset",
            )
            compiled = re.compile(pattern, re.IGNORECASE)
            self.assertIsNotNone(compiled)

    def test_tier_100_collision_exceptions_precede_generic(self) -> None:
        tier_by_id = {r["id"]: r["priority"] for r in DATA["rules"]}
        for rid in (
            "over_airpods_max", "over_freebuds_studio", "open_bose_ultra_open",
            "tws_bose_qc_earbuds", "tws_sony_linkbuds_s_fit", "open_sony_linkbuds",
            "open_nothing_ear_open", "neck_series_m32_m33", "tws_series_compact",
            "tws_beats_solo_buds", "tws_beats_studio_buds", "neck_beats_flex",
            "open_honor_earbuds_open", "neck_realme_buds_wireless", "open_baseus_mc1",
            "over_qcy_h3_h4", "neck_jbl_tune_live_neckband",
            "over_jabra_elite_45h_85h", "neck_jabra_elite_25e",
        ):
            self.assertEqual(tier_by_id[rid], 100, rid)


class ClassificationTests(unittest.TestCase):
    def test_at_least_120_real_broadcast_cases(self) -> None:
        self.assertGreaterEqual(len(CASES), 120)
        self.assertEqual(len(CASES), len({name for name, _ in CASES}), "duplicate case name")
        per_cat = Counter(expected for _, expected in CASES)
        self.assertEqual(set(per_cat), set(REQUIRED_CATEGORIES)-{"generic"})
        for cat in REQUIRED_CATEGORIES[:-1]:
            self.assertGreaterEqual(per_cat[cat], 20, f"too few cases for {cat}")

    def test_all_real_broadcast_names(self) -> None:
        for name, expected in CASES:
            with self.subTest(name=name):
                actual, rule_id = classify_with_rule(name)
                self.assertEqual(actual, expected, f"{name!r} matched {rule_id}")
                self.assertIsNotNone(rule_id)

    def test_rename_prefix_find_my_and_le_variants(self) -> None:
        for name, expected in RENAME_VARIANTS:
            with self.subTest(name=name):
                self.assertEqual(classify(name), expected)

    def test_mixed_case(self) -> None:
        for name, expected in MIXED_CASE:
            with self.subTest(name=name):
                self.assertEqual(classify(name), expected)

    def test_unknown_names_fall_back_to_none(self) -> None:
        for name in UNKNOWN_NAMES:
            with self.subTest(name=name):
                self.assertIsNone(classify(name), f"{name!r} unexpectedly matched")

    def test_blank_inputs_fall_back_to_none(self) -> None:
        for value in BLANK_INPUTS:
            with self.subTest(value=value):
                self.assertIsNone(classify(value))

    def test_collision_traps(self) -> None:
        traps = [
            ("AirPods Max", "overear", "over_airpods_max"),
            ("AirPods Pro", "tws", "tws_apple_airpods"),
            ("HUAWEI FreeBuds Studio", "overear", "over_freebuds_studio"),
            ("HUAWEI FreeBuds Pro 4", "tws", "tws_huawei_freebuds"),
            ("Bose Ultra Open Earbuds", "openear", "open_bose_ultra_open"),
            ("Bose QuietComfort Ultra Earbuds", "tws", "tws_bose_qc_earbuds"),
            ("Bose QuietComfort Ultra Headphones", "overear", "over_bose_quietcomfort"),
            ("Sony LinkBuds S", "tws", "tws_sony_linkbuds_s_fit"),
            ("Sony LinkBuds Open", "openear", "open_sony_linkbuds"),
            (sample("neck_series_m32_m33", " M32"), "neckband", "neck_series_m32_m33"),
            (sample("neck_series_m32_m33", " M33"), "neckband", "neck_series_m32_m33"),
            (sample("tws_series_compact"), "tws", "tws_series_compact"),
            ("Nothing Ear (open)", "openear", "open_nothing_ear_open"),
            ("Nothing Ear (a)", "tws", "tws_nothing_ear"),
            ("Nothing Headphone (1)", "overear", "over_nothing_headphone"),
            ("Beats Solo Buds", "tws", "tws_beats_solo_buds"),
            ("Beats Solo4", "overear", "over_beats_studio_solo"),
            ("Beats Studio Buds +", "tws", "tws_beats_studio_buds"),
            ("Beats Studio Pro", "overear", "over_beats_studio_solo"),
            ("Beats Flex", "neckband", "neck_beats_flex"),
            ("HONOR Earbuds Open", "openear", "open_honor_earbuds_open"),
            ("HONOR Earbuds 3 Pro", "tws", "tws_honor_earbuds"),
            ("Realme Buds Wireless 3", "neckband", "neck_realme_buds_wireless"),
            ("Realme Buds Air 6 Pro", "tws", "tws_realme_buds"),
            ("Baseus Bowie MC1", "openear", "open_baseus_mc1"),
            ("Baseus Bowie EZ10", "tws", "tws_baseus_bowie"),
            ("Marshall Mid A.N.C.", "overear", "over_marshall_major"),
            ("Marshall Middleton", "speaker", "speaker_marshall"),
            ("JBL Tune 125BT", "neckband", "neck_jbl_tune_live_neckband"),
            ("JBL Tune 520BT", "overear", "over_jbl_tour_one_live_tune"),
            ("JBL Tune Buds 2", "tws", "tws_jbl"),
            ("Jabra Elite 85h", "overear", "over_jabra_elite_45h_85h"),
            ("Jabra Elite 85t", "tws", "tws_jabra_elite"),
            ("Sennheiser Accentum True Wireless", "tws", "tws_sennheiser_accentum_tw"),
            ("Sennheiser Accentum Plus", "overear", "over_sennheiser_accentum"),
            ("Sony ULT WEAR", "overear", "over_sony_wh"),
            ("Sony ULT FIELD 1", "speaker", "speaker_sony_srs"),
        ]
        for name, expected, expected_rule in traps:
            with self.subTest(name=name):
                actual, rule_id = classify_with_rule(name)
                self.assertEqual(actual, expected)
                self.assertEqual(rule_id, expected_rule)

    def test_every_rule_is_reachable_and_covered(self) -> None:
        matched: Counter[str] = Counter()
        for name, expected in CASES:
            category, rule_id = classify_with_rule(name)
            self.assertEqual(category, expected)
            self.assertIsNotNone(rule_id)
            matched[rule_id] += 1
        all_ids = {r["id"] for r in DATA["rules"]}
        missing = sorted(all_ids - set(matched))
        self.assertEqual(missing, [], f"rules without a test case: {missing}")


class PerformanceTests(unittest.TestCase):
    def test_1000_matches_average_under_1ms(self) -> None:
        names = [name for name, _ in CASES]
        # Warm up compiled regex caches and branch prediction.
        for name in names[:100]:
            classify(name)

        # 1,000 mixed real-name classifications (cycling the full corpus).
        calls = 1000
        start = time.perf_counter()
        for i in range(calls):
            result = classify(names[i % len(names)])
            self.assertIsNotNone(result)
        elapsed_mixed = time.perf_counter() - start
        avg_mixed_ms = elapsed_mixed * 1000.0 / calls

        # 1,000 worst-case misses: every rule is tested and fails.
        unknown = UNKNOWN_NAMES[0]
        start = time.perf_counter()
        for _ in range(calls):
            result = classify(unknown)
            self.assertIsNone(result)
        elapsed_miss = time.perf_counter() - start
        avg_miss_ms = elapsed_miss * 1000.0 / calls

        PERF_RESULTS["mixed_ms"] = avg_mixed_ms
        PERF_RESULTS["miss_ms"] = avg_miss_ms
        print(
            f"\n  [perf] 1000 mixed matches avg = {avg_mixed_ms:.4f} ms/call; "
            f"1000 worst-case misses avg = {avg_miss_ms:.4f} ms/call "
            f"(limit {MAX_AVG_MS:.1f} ms/call)"
        )
        self.assertLess(
            avg_mixed_ms, MAX_AVG_MS,
            f"mixed avg {avg_mixed_ms:.4f} ms/call >= {MAX_AVG_MS} ms",
        )
        self.assertLess(
            avg_miss_ms, MAX_AVG_MS,
            f"miss avg {avg_miss_ms:.4f} ms/call >= {MAX_AVG_MS} ms",
        )


def print_report() -> None:
    rules = DATA["rules"]
    cat_counts = Counter(r["category"] for r in rules)
    tier_counts = Counter(r["priority"] for r in rules)
    per_case = Counter(expected for _, expected in CASES)
    size = len(COMPACT_BYTES)
    total_cases = len(CASES) + len(RENAME_VARIANTS) + len(MIXED_CASE) + len(UNKNOWN_NAMES) + len(BLANK_INPUTS)
    print("=" * 68)
    print("HeadphoneBadge Catalog Test Report")
    print(f"  compact JSON : {size} bytes / {size / 1024:.2f} KiB / {size / 1000:.2f} kB")
    print(f"  rules        : {len(rules)} (tiers 100/200/300 = {tier_counts[100]}/{tier_counts[200]}/{tier_counts[300]})")
    print("  categories   : " + ", ".join(f"{c}={cat_counts[c]}" for c in REQUIRED_CATEGORIES))
    print(f"  cases        : {len(CASES)} broadcast + {len(RENAME_VARIANTS)} rename/prefix + {len(MIXED_CASE)} mixed-case + {len(UNKNOWN_NAMES)} unknown + {len(BLANK_INPUTS)} blank = {total_cases}")
    print("  broadcast per category: " + ", ".join(f"{c}={per_case[c]}" for c in REQUIRED_CATEGORIES))
    print("=" * 68)


def main() -> int:
    print_report()
    suite = unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__])
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    raise SystemExit(main())

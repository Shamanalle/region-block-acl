#!/usr/bin/env python3
"""Render CurseForge <=840px banners/screenshots and 16:9 gallery cards.

Usage:
    python docs/gallery/render.py
"""
from __future__ import annotations

import functools
import http.server
import os
import shutil
import threading
import urllib.parse
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs"
IMAGES = DOCS / "images"
CF_OUT = IMAGES / "curseforge"
GAL_OUT = IMAGES / "gallery"

MAX_CURSEFORGE_WIDTH = 840
MAX_GALLERY_BYTES = 990 * 1024  # Keep strictly < 1 MiB for Modrinth & CurseForge


def find_browser_executable() -> str | None:
    candidates = [
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        shutil.which("google-chrome"),
        shutil.which("chromium"),
        shutil.which("chromium-browser"),
    ]
    for candidate in candidates:
        if candidate and Path(candidate).is_file():
            return str(candidate)
    return None


def optimize_png(path: Path, max_bytes: int | None = None) -> None:
    with Image.open(path) as im:
        im.save(path, format="PNG", optimize=True, compress_level=9)
    if max_bytes is None or path.stat().st_size <= max_bytes:
        return
    # Preserve truecolor quality if slightly over 1 MiB only by stripping alpha first;
    # fall back to smooth 256-color quantization only when strictly needed.
    with Image.open(path) as im:
        rgb = im.convert("RGB")
        rgb.save(path, format="PNG", optimize=True, compress_level=9)
    if path.stat().st_size <= max_bytes:
        return
    with Image.open(path) as im:
        rgb = im.convert("RGB")
        quant = rgb.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.FLOYDSTEINBERG)
        quant.save(path, format="PNG", optimize=True, compress_level=9)


def make_840_copy(src: Path, dst: Path) -> None:
    with Image.open(src) as im:
        w, h = im.size
        if w > MAX_CURSEFORGE_WIDTH:
            new_h = round(h * (MAX_CURSEFORGE_WIDTH / w))
            im = im.resize((MAX_CURSEFORGE_WIDTH, new_h), Image.Resampling.LANCZOS)
        im.save(dst, format="PNG", optimize=True, compress_level=9)


def build_url(base_url: str, rel_page: str, params: list[tuple[str, str]]) -> str:
    query = urllib.parse.urlencode(params)
    return f"{base_url}/{rel_page}?{query}"


def main() -> None:
    CF_OUT.mkdir(parents=True, exist_ok=True)
    GAL_OUT.mkdir(parents=True, exist_ok=True)

    class QuietHandler(http.server.SimpleHTTPRequestHandler):
        def log_message(self, format: str, *args: object) -> None:
            pass

    handler = functools.partial(QuietHandler, directory=str(DOCS))
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
    port = server.server_address[1]
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    base_url = f"http://127.0.0.1:{port}"

    exe = find_browser_executable()
    try:
        with sync_playwright() as p:
            launch_kwargs = {"headless": True}
            if exe:
                launch_kwargs["executable_path"] = exe
            browser = p.chromium.launch(**launch_kwargs)
            try:
                # 1. CurseForge 840 px description banners
                cf_page = browser.new_page(viewport={"width": 840, "height": 200}, device_scale_factor=1)

                banner_jobs: list[tuple[str, list[tuple[str, str]]]] = [
                    (
                        "facts.png",
                        [
                            ("facts", "1"),
                            ("accent", "#f5b841"),
                            ("fact", "Requires|WorldGuard (Vault optional)"),
                            ("fact", "Servers|Paper · Purpur · Folia · Spigot"),
                            ("fact", "Minecraft|1.20.4 – 26.4.1 · Vanilla clients"),
                        ],
                    ),
                    (
                        "heading-acl.png",
                        [
                            ("accent", "#f5b841"),
                            ("title", "Per-Block Access & Anti-Bypass"),
                            ("text", "Four modes, per-block whitelists, and 1-to-1 double-block locks — zero child regions"),
                        ],
                    ),
                    (
                        "heading-flags.png",
                        [
                            ("accent", "#58d68d"),
                            ("title", "33-Flag Visual WorldGuard GUI"),
                            ("text", "Multi-page /rgflags editor with custom flags, Vault pricing, and 24h time-lock display"),
                        ],
                    ),
                    (
                        "heading-install.png",
                        [
                            ("accent", "#a98bff"),
                            ("title", "Install & Quick Start"),
                            ("text", "Drop into plugins/ alongside WorldGuard — players join on vanilla Minecraft"),
                        ],
                    ),
                ]

                for filename, params in banner_jobs:
                    url = build_url(base_url, "gallery/banner.html", params)
                    cf_page.goto(url, wait_until="networkidle")
                    cf_page.evaluate("document.fonts.ready")
                    out_path = CF_OUT / filename
                    cf_page.locator(".box").screenshot(path=str(out_path), omit_background=True)
                    optimize_png(out_path)

                # 2. CurseForge 840 px screenshot copies
                for shot_name in ("block-acl-gui.png", "whitelist-gui.png", "particles-edit.png", "flags-gui.png"):
                    make_840_copy(IMAGES / shot_name, CF_OUT / shot_name)

                # 3. 1440x810 Store Gallery cards (1:1 native 1120x625 screenshots, < 1 MiB truecolor PNGs)
                gal_page = browser.new_page(viewport={"width": 1440, "height": 810}, device_scale_factor=1)

                gallery_jobs: list[tuple[str, list[tuple[str, str]]]] = [
                    (
                        "cover.png",
                        [
                            ("cover", "1"),
                            ("for", "For WorldGuard"),
                            ("title", "Region Block Access"),
                            (
                                "text",
                                "Lock personal chests from members, share single doors with guests or whitelisted friends, and edit 33 WorldGuard flags in a clean GUI.",
                            ),
                            ("chip", "4 ACL Modes"),
                            ("chip", "Per-Block Whitelist"),
                            ("chip", "Anti-Bypass"),
                            ("chip", "33-Flag GUI"),
                            ("chip", "Folia Ready"),
                            ("shot", "../images/block-acl-gui.png"),
                            ("loaders", "<b>Paper · Purpur · Folia · Spigot</b> &nbsp;·&nbsp; Minecraft 1.20.4 – 26.4.1"),
                        ],
                    ),
                    (
                        "card-acl.png",
                        [
                            ("title", "Per-Block Access Editor (/rgblock)"),
                            (
                                "text",
                                "Shift+Right-Click any chest, door, or lectern to pick Allow All, Deny Guests, Owner Only, or Whitelist.",
                            ),
                            ("shot", "../images/block-acl-gui.png"),
                        ],
                    ),
                    (
                        "card-whitelist.png",
                        [
                            ("title", "Per-Block Trusted Player Whitelist"),
                            (
                                "text",
                                "Grant specific players access to one block via GUI or /rgblock trust — without adding them to the region.",
                            ),
                            ("shot", "../images/whitelist-gui.png"),
                        ],
                    ),
                    (
                        "card-particles.png",
                        [
                            ("title", "Interactive Particle Edit Mode & Highlights"),
                            (
                                "text",
                                "Color-coded particles highlight configured blocks while editing or for 15 seconds with /rgblock show.",
                            ),
                            ("shot", "../images/particles-edit.png"),
                        ],
                    ),
                    (
                        "card-flags.png",
                        [
                            ("title", "33-Flag Visual WorldGuard GUI (/rgflags)"),
                            (
                                "text",
                                "Multi-page flags editor with parent inheritance badges, 24h time presets, custom flags, Reset All & Vault.",
                            ),
                            ("shot", "../images/flags-gui.png"),
                        ],
                    ),
                ]

                for filename, params in gallery_jobs:
                    url = build_url(base_url, "gallery/page.html", params)
                    gal_page.goto(url, wait_until="networkidle")
                    gal_page.evaluate("document.fonts.ready")
                    out_path = GAL_OUT / filename
                    gal_page.screenshot(path=str(out_path))
                    optimize_png(out_path, max_bytes=MAX_GALLERY_BYTES)

                # 4. 1280x640 GitHub / README social preview card (real in-game screenshot + 26.4.1)
                social_page = browser.new_page(viewport={"width": 1280, "height": 640}, device_scale_factor=1)
                social_url = build_url(
                    base_url,
                    "gallery/page.html",
                    [
                        ("social", "1"),
                        ("for", "For WorldGuard"),
                        ("title", "RegionBlockACL"),
                        (
                            "text",
                            "Per-block access control, trusted player whitelists, airtight anti-bypass locks, and a 33-flag visual GUI.",
                        ),
                        ("chip", "4 ACL Modes"),
                        ("chip", "Per-Block Whitelist"),
                        ("chip", "33-Flag GUI"),
                        ("chip", "Folia Ready"),
                        ("shot", "../images/particles-edit.png"),
                        ("loaders", "<b>Paper · Purpur · Folia · Spigot</b> &nbsp;·&nbsp; Minecraft 1.20.4 – 26.4.1"),
                    ],
                )
                social_page.goto(social_url, wait_until="networkidle")
                social_page.evaluate("document.fonts.ready")
                social_path = IMAGES / "social-preview.png"
                social_page.screenshot(path=str(social_path))
                optimize_png(social_path, max_bytes=MAX_GALLERY_BYTES)
            finally:
                browser.close()
    finally:
        server.shutdown()

    print("Rendered CurseForge assets (<= 840 px):")
    for p in sorted(CF_OUT.glob("*.png")):
        with Image.open(p) as im:
            print(f"  {p.relative_to(ROOT)}: {im.size[0]}x{im.size[1]}, {p.stat().st_size / 1024:.1f} KiB")
    print("Rendered Gallery cards (< 1 MiB):")
    for p in sorted(GAL_OUT.glob("*.png")):
        with Image.open(p) as im:
            print(f"  {p.relative_to(ROOT)}: {im.size[0]}x{im.size[1]}, {p.stat().st_size / 1024:.1f} KiB")


if __name__ == "__main__":
    main()

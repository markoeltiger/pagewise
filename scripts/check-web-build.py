#!/usr/bin/env python3
"""Guard the packaged web build (PW-048): it must keep its Content-Security-Policy
meta tag and must not gain an inline <script> or <style> block, which would force
'unsafe-inline' into the policy. Run from the repo root after the wasm build."""
import re
import sys

PATH = "composeApp/build/dist/wasmJs/productionExecutable/index.html"


def main() -> int:
    try:
        html = open(PATH, encoding="utf-8").read()
    except FileNotFoundError:
        return fail(f"no packaged index.html at {PATH}")

    if "Content-Security-Policy" not in html:
        return fail("packaged index.html has no Content-Security-Policy meta tag")
    if "script-src 'self' 'wasm-unsafe-eval'" not in html:
        return fail("CSP must allow script-src 'self' 'wasm-unsafe-eval' for the wasm app")
    if re.search(r"<script(?![^>]*\bsrc=)[^>]*>\s*\S", html, re.IGNORECASE):
        return fail("packaged index.html contains an inline script")
    if re.search(r"<style", html, re.IGNORECASE):
        return fail("packaged index.html contains an inline style block")
    if re.search(r"(?:src|href)\s*=\s*[\"']https?://", html, re.IGNORECASE):
        return fail("packaged index.html loads a third-party URL")
    print("web build ok: CSP meta present, no inline script or style, no third-party URL")
    return 0


def fail(msg: str) -> int:
    print(f"web build check failed: {msg}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())

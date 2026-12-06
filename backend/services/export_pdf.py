"""Create downloadable PDFs from the user's current, unsaved screen state."""
from __future__ import annotations

import re


def mask_text(value: object, secrets: list[str]) -> str:
    text = str(value) if value is not None else ''
    for secret in sorted(set(secrets), key=len, reverse=True):
        if not secret:
            continue
        digits = re.sub(r'\D', '', secret)
        if len(digits) >= 8:
            pattern = r'(?<!\d)' + r'[\s.\-]*'.join(map(re.escape, digits)) + r'(?!\d)'
            text = re.sub(pattern, '[민감정보 가림]', text)
        else:
            text = text.replace(secret, '[민감정보 가림]')
    text = re.sub(r'(?<!\d)01[016789][\s.\-]?\d{3,4}[\s.\-]?\d{4}(?!\d)', '[연락처 가림]', text)
    text = re.sub(r'(계좌(?:번호)?\s*[:：]?\s*(?:[가-힣A-Za-z]{2,8}\s*)?)(\d[\d\s-]{6,}\d)', r'\1[계좌번호 가림]', text)
    text = re.sub(r'(?<![\d-])(?!\d{4}-\d{2}-\d{2}(?!\d))\d{2,6}[- ]\d{2,6}[- ]\d{2,8}(?:[- ]\d{1,6})?(?![\d-])', '[번호 가림]', text)
    text = re.sub(r'(?<!\d)\d{10,20}(?!\d)', '[번호 가림]', text)
    return text


def make_pdf(kind: str, data: dict) -> bytes:
    from backend.services.pdf_layout import make_pdf as render
    return render(kind, data)

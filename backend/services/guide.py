"""JSON 기반 공식 대응 가이드."""
from __future__ import annotations

import json
from functools import lru_cache
from pathlib import Path

from backend.schemas.analysis import GuideStep

GUIDE_PATH = Path(__file__).resolve().parent.parent / "data" / "response_guides.json"


@lru_cache(maxsize=1)
def _load() -> dict[str, list[GuideStep]]:
    raw = json.loads(GUIDE_PATH.read_text(encoding="utf-8"))
    return {key: [GuideStep(**s) for s in steps] for key, steps in raw["guides"].items()}


def available_types() -> list[str]:
    return list(_load().keys())


def get_guides(fraud_type_code: str) -> list[GuideStep]:
    return [g.model_copy() for g in _load().get(fraud_type_code, [])]


def with_extra_steps(fraud_type_code: str, extra: list[tuple[str, str]]) -> list[GuideStep]:
    """공식 가이드 뒤에 사건별 AI 추가 안내를 'AI 생성'으로 붙인다."""
    steps = get_guides(fraud_type_code)
    for title, description in extra[:2]:
        steps.append(GuideStep(step=len(steps) + 1, title=title, description=description, source="AI 생성"))
    return steps

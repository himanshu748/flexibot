"""Validation and per-turn accounting for streamed function calls."""
import json
from typing import Any

from pydantic import BaseModel, ConfigDict, Field, ValidationError


class Arguments(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True, str_strip_whitespace=True)


class Search(Arguments):
    query: str = Field(min_length=1, max_length=2000)
    limit: int = Field(default=5, ge=1, le=20)
    deep_scrape: bool = False


class Run(Arguments):
    command: str = Field(min_length=1, max_length=12000)


class Image(Arguments):
    prompt: str = Field(min_length=1, max_length=12000)
    size: str = Field(pattern=r"^[1-9][0-9]{1,3}x[1-9][0-9]{1,3}$")


BUILTINS = {"firecrawl_search": Search, "agentbox_run": Run, "generate_image": Image}
MAX_CALLS = 8
MAX_INPUT = 16384


def _unique_fields(items: list[tuple[str, Any]]) -> dict[str, Any]:
    obj = dict(items)
    if len(obj) != len(items):
        raise ValueError("Repeated field")
    return obj


class ToolTurn:
    def __init__(self, tools: list[dict[str, Any]], image_size: str):
        self.schemas = {t["function"]["name"]: t["function"].get("parameters", {}) for t in tools}
        self.image_size = image_size
        self.seen: set[str] = set()
        self.ids: set[str] = set()
        self.remaining = MAX_CALLS

    def validate(self, name: str, raw: str) -> dict[str, Any]:
        if name not in self.schemas:
            raise ValueError("Tool unavailable for this turn.")
        try:
            if len(raw) > MAX_INPUT:
                raise ValueError
            args = json.loads(raw, object_pairs_hook=_unique_fields)
            if not isinstance(args, dict):
                raise ValueError
            if name == "generate_image":
                args.setdefault("size", self.image_size)
            if name in BUILTINS:
                args = BUILTINS[name].model_validate(args).model_dump()
            else:
                schema = self.schemas[name] or {}
                if not set(schema.get("required", [])).issubset(args):
                    raise ValueError
                if schema.get("additionalProperties") is False and args.keys() - schema.get("properties", {}).keys():
                    raise ValueError
            fingerprint = json.dumps([name, args], sort_keys=True, allow_nan=False)
        except (ValueError, TypeError, RecursionError, ValidationError):
            raise ValueError("Invalid tool arguments. Check the required fields and types.") from None
        if fingerprint in self.seen:
            raise ValueError("Duplicate call skipped. Use the previous result.")
        self.seen.add(fingerprint)
        return args

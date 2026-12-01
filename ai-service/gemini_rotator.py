"""
Multi-account Gemini API key rotator with automatic 3.x Flash model fallback and fail-fast timeouts.
"""

import os
import time
import itertools
from typing import List, Optional
from google import genai
from google.genai import types
from google.genai.errors import APIError


class GeminiKeyRotator:
    FALLBACK_MODELS = [
        "gemini-3.8-flash",
        "gemini-3.7-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
    ]

    RETRYABLE_CODES = (
        "429", "RESOURCE_EXHAUSTED",
        "500", "502", "503", "504",
        "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL",
    )

    def __init__(self, api_keys: Optional[List[str]] = None, timeout_ms: int = 30000):
        if api_keys is None:
            raw_keys = os.environ.get("GEMINI_API_KEYS", "") or os.environ.get("GEMINI_API_KEY", "")
            api_keys = raw_keys.split(",")

        self.api_keys = [k.strip() for k in api_keys if k and k.strip()]
        self.key_cycle = itertools.cycle(self.api_keys) if self.api_keys else None
        self.http_options = types.HttpOptions(
            timeout=timeout_ms,
            retry_options=types.HttpRetryOptions(attempts=1),
        )

    def is_configured(self) -> bool:
        return bool(self.api_keys) and "AI_MOCK_ONLY" not in os.environ

    def generate_content(self, prompt: str, models: Optional[List[str]] = None) -> str:
        if not self.api_keys:
            raise ValueError("No Gemini API keys configured in GEMINI_API_KEYS or GEMINI_API_KEY.")

        model_list = models or self.FALLBACK_MODELS
        last_error = None

        for model_name in model_list:
            for _ in range(len(self.api_keys)):
                key = next(self.key_cycle)
                try:
                    client = genai.Client(api_key=key, http_options=self.http_options)
                    response = client.models.generate_content(
                        model=model_name,
                        contents=prompt,
                    )
                    if response and response.text:
                        return response.text
                except APIError as e:
                    last_error = e
                    err_msg = str(e)
                    if "404" in err_msg or "NOT_FOUND" in err_msg:
                        break
                    if any(code in err_msg for code in self.RETRYABLE_CODES):
                        time.sleep(1)
                        continue
                    raise e
                except Exception as e:
                    last_error = e
                    time.sleep(1)
                    continue

        raise RuntimeError(f"All Gemini keys and fallback models failed. Last error: {last_error}")
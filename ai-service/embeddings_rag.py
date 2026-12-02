"""
Vector Embeddings & Cosine Similarity retrieval using Gemini embedding models
(gemini-embedding-2 / gemini-embedding-001) with automatic multi-key rotation.
"""

import math
import re
from typing import List, Dict, Optional
from google import genai

from gemini_rotator import GeminiKeyRotator


EMBEDDING_MODELS = ["gemini-embedding-001", "gemini-embedding-2"]


def cosine_similarity(vec_a: List[float], vec_b: List[float]) -> float:
    if not vec_a or not vec_b or len(vec_a) != len(vec_b):
        return 0.0
    dot = sum(a * b for a, b in zip(vec_a, vec_b))
    norm_a = math.sqrt(sum(a * a for a in vec_a))
    norm_b = math.sqrt(sum(b * b for b in vec_b))
    if norm_a == 0.0 or norm_b == 0.0:
        return 0.0
    return dot / (norm_a * norm_b)


def _keyword_score(query: str, text: str) -> float:
    q_tokens = set(re.findall(r"[a-z0-9]+", (query or "").lower()))
    t_tokens = set(re.findall(r"[a-z0-9]+", (text or "").lower()))
    if not q_tokens or not t_tokens:
        return 0.0
    return len(q_tokens.intersection(t_tokens)) / math.sqrt(len(q_tokens) * len(t_tokens))


def embed_texts(texts: List[str], rotator: Optional[GeminiKeyRotator] = None) -> Optional[List[List[float]]]:
    active_rotator = rotator or GeminiKeyRotator()
    if not active_rotator.is_configured() or not texts:
        return None

    for model_name in EMBEDDING_MODELS:
        for _ in range(len(active_rotator.api_keys)):
            key = next(active_rotator.key_cycle)
            try:
                client = genai.Client(api_key=key, http_options=active_rotator.http_options)
                result = client.models.embed_content(model=model_name, contents=texts)
                if result and getattr(result, "embeddings", None) and len(result.embeddings) == len(texts):
                    return [list(e.values) for e in result.embeddings]
            except Exception:
                continue
    return None


def semantic_search_chunks(
    query: str,
    chunks: List[Dict],
    top_k: int = 5,
    rotator: Optional[GeminiKeyRotator] = None,
) -> List[Dict]:
    """Ranks transcript chunks by Gemini embedding cosine similarity, falling back to TF keyword overlap."""
    if not chunks:
        return []

    texts = [c.get("text", "") for c in chunks]
    vectors = embed_texts([query] + texts, rotator=rotator)

    scored = []
    if vectors and len(vectors) == len(texts) + 1:
        query_vec = vectors[0]
        for idx, (chunk, doc_vec) in enumerate(zip(chunks, vectors[1:])):
            sim = cosine_similarity(query_vec, doc_vec)
            enriched = dict(chunk)
            enriched["similarity_score"] = round(sim, 4)
            enriched["retrieval_mode"] = "VECTOR_EMBEDDING"
            scored.append((sim, -idx, enriched))
    else:
        for idx, chunk in enumerate(chunks):
            sim = _keyword_score(query, chunk.get("text", ""))
            enriched = dict(chunk)
            enriched["similarity_score"] = round(sim, 4)
            enriched["retrieval_mode"] = "KEYWORD_FALLBACK"
            scored.append((sim, -idx, enriched))

    scored.sort(reverse=True)
    return [item[2] for item in scored[:top_k]]
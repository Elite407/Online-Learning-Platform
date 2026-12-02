"""
Adaptive AI & ML helpers:
1. Subtopic Auto-Tagging (AI_SUGGESTED)
2. Transcript-Grounded Misconception Explanations (RAG)
3. Weak-Subtopic Practice Question Generation
4. Tag Co-occurrence / PMI Calculation (Phase 4 graph prior)
"""

import json
import math
import re
from collections import Counter
from typing import List, Dict, Optional

from gemini_rotator import GeminiKeyRotator
from transcript_loader import fetch_youtube_transcript, group_transcript_chunks
from embeddings_rag import semantic_search_chunks


def _extract_json_block(text: str):
    cleaned = re.sub(r"^```(?:json)?\s*|\s*```$", "", (text or "").strip(), flags=re.MULTILINE)
    return json.loads(cleaned)


def auto_tag_question(
    question_text: str,
    available_subtopics: List[str],
    rotator: Optional[GeminiKeyRotator] = None,
) -> List[Dict]:
    if not question_text or not available_subtopics:
        return []

    active_rotator = rotator or GeminiKeyRotator()
    if active_rotator.is_configured():
        prompt = f"""Assign 1 to 3 relevant subtopics with weights (0.1 to 1.0) for this quiz question.
Return ONLY a valid JSON array like: [{{"name": "<subtopic>", "weight": 0.70, "source": "AI_SUGGESTED"}}]

Available Subtopics: {json.dumps(available_subtopics)}
Question: "{question_text}"
"""
        try:
            raw = active_rotator.generate_content(prompt)
            parsed = _extract_json_block(raw)
            if isinstance(parsed, list) and parsed:
                return [
                    {
                        "name": str(item.get("name", available_subtopics[0])),
                        "weight": min(1.0, max(0.05, float(item.get("weight", 0.5)))),
                        "source": "AI_SUGGESTED",
                    }
                    for item in parsed[:3]
                ]
        except Exception:
            pass

    # Deterministic fallback: keyword overlap scoring
    q_words = set(re.findall(r"[a-z0-9]+", question_text.lower()))
    matches = []
    for sub in available_subtopics:
        s_words = set(re.findall(r"[a-z0-9]+", sub.lower()))
        score = len(q_words.intersection(s_words))
        if score > 0:
            matches.append((score, sub))
    matches.sort(reverse=True)
    if not matches:
        return [{"name": available_subtopics[0], "weight": 1.0, "source": "AI_SUGGESTED"}]

    total = sum(m[0] for m in matches[:3])
    return [
        {"name": sub, "weight": round(score / total, 3), "source": "AI_SUGGESTED"}
        for score, sub in matches[:3]
    ]


def explain_adaptive_mistake(
    question_text: str,
    submitted_answer: str,
    correct_answer: str,
    video_id: Optional[str] = None,
    lecture_title: str = "Course Lecture",
    transcript_text: Optional[str] = None,
    rotator: Optional[GeminiKeyRotator] = None,
) -> Dict:
    chunks = []
    if video_id:
        lines = fetch_youtube_transcript(video_id, lecture_title)
        chunks = group_transcript_chunks(lines, window_size=8)
    elif transcript_text:
        chunks = [{"lecture_title": lecture_title, "timestamp": "00:00", "start_seconds": 0, "text": transcript_text}]

    matched = semantic_search_chunks(f"{question_text} {correct_answer}", chunks, top_k=3) if chunks else []
    citations = [
        {"lectureTitle": c.get("lecture_title", lecture_title), "timestamp": c.get("timestamp", "00:00"), "excerpt": c.get("text", "")[:180]}
        for c in matched
    ]
    context_str = "\n".join(f"[{c.get('lecture_title')} @ {c.get('timestamp')}]: {c.get('text')}" for c in matched)

    active_rotator = rotator or GeminiKeyRotator()
    if active_rotator.is_configured():
        prompt = f"""Explain concisely why the student's answer is wrong and what misconception likely caused it.
Ground your explanation in the lecture transcript context if provided and cite timestamps [mm:ss].

Question: {question_text}
Student Submitted: {submitted_answer}
Correct Answer: {correct_answer}
Lecture Context:
{context_str or "No transcript provided."}
"""
        try:
            explanation = active_rotator.generate_content(prompt)
            return {"explanation": explanation, "citations": citations, "mode": "GEMINI_RAG"}
        except Exception:
            pass

    ts = citations[0]["timestamp"] if citations else "00:00"
    return {
        "explanation": (
            f"Your answer '{submitted_answer}' does not satisfy the concept tested here. "
            f"The expected answer is '{correct_answer}'. Review {lecture_title} @ [{ts}] to clarify this concept."
        ),
        "citations": citations,
        "mode": "DETERMINISTIC_FALLBACK",
    }


def generate_adaptive_question(
    target_subtopics: List[str],
    course_title: str = "Course",
    difficulty: str = "MEDIUM",
    rotator: Optional[GeminiKeyRotator] = None,
) -> Dict:
    topics = target_subtopics or ["Core Fundamentals"]
    active_rotator = rotator or GeminiKeyRotator()
    if active_rotator.is_configured():
        prompt = f"""Generate 1 {difficulty} difficulty multiple-choice practice question for "{course_title}" covering {json.dumps(topics)}.
Return ONLY valid JSON:
{{"questionText": "...", "options": ["A", "B", "C", "D"], "correctAnswer": "A", "explanation": "...", "difficulty": "{difficulty}", "subtopics": {json.dumps(topics)}, "origin": "AI_GENERATED"}}
"""
        try:
            raw = active_rotator.generate_content(prompt)
            parsed = _extract_json_block(raw)
            if isinstance(parsed, dict) and parsed.get("questionText"):
                parsed["origin"] = "AI_GENERATED"
                return parsed
        except Exception:
            pass

    topic_label = ", ".join(topics)
    return {
        "questionText": f"[{difficulty}] Which statement best describes the key principle of {topic_label} in {course_title}?",
        "options": [
            f"Applies core invariant of {topic_label}",
            "Ignores boundary constraints completely",
            "Assumes unbounded memory allocation",
            "Skips validation checks",
        ],
        "correctAnswer": f"Applies core invariant of {topic_label}",
        "explanation": f"Correct understanding of {topic_label} requires enforcing core invariants and boundary conditions.",
        "difficulty": difficulty,
        "subtopics": topics,
        "origin": "AI_GENERATED",
    }


def compute_tag_cooccurrence(tag_sets: List[List[int]]) -> List[Dict]:
    """Computes normalized PMI co-occurrence scores for subtopic pairs (subtopic_a_id < subtopic_b_id)."""
    total_docs = len(tag_sets)
    if total_docs == 0:
        return []

    single_counts = Counter()
    pair_counts = Counter()
    for tags in tag_sets:
        unique_tags = sorted(set(tags))
        for t in unique_tags:
            single_counts[t] += 1
        for i in range(len(unique_tags)):
            for j in range(i + 1, len(unique_tags)):
                pair_counts[(unique_tags[i], unique_tags[j])] += 1

    results = []
    for (a, b), joint in pair_counts.items():
        p_ab = joint / total_docs
        p_a = single_counts[a] / total_docs
        p_b = single_counts[b] / total_docs
        pmi = math.log(p_ab / (p_a * p_b)) if (p_ab > 0 and p_a > 0 and p_b > 0) else 0.0
        npmi = pmi / (-math.log(p_ab)) if p_ab < 1.0 else 1.0
        results.append({"subtopic_a_id": a, "subtopic_b_id": b, "score": round(max(0.0, min(1.0, npmi)), 4)})

    results.sort(key=lambda r: r["score"], reverse=True)
    return results
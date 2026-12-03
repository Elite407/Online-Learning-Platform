"""
Instructor AI Copilot helpers (Steps 67-69: FR-I53, FR-I54, FR-I55).

Reuses:
- GeminiKeyRotator (timeout_ms=4500 for NFR-04 5-second budget)
- fetch_youtube_transcript & group_transcript_chunks (YouTube transcript grounding)
- semantic_search_chunks (vector/keyword RAG chunk retrieval)
- _extract_json_block (resilient JSON extraction from LLM output)
"""

import json
import re
from typing import Any, Dict, List, Optional

from adaptive_ai import _extract_json_block
from embeddings_rag import semantic_search_chunks
from gemini_rotator import GeminiKeyRotator
from transcript_loader import fetch_youtube_transcript, group_transcript_chunks


ALLOWED_QUESTION_TYPES = (
    "MULTIPLE_CHOICE",
    "MULTIPLE_SELECT",
    "TRUE_FALSE",
    "NUMERICAL",
    "DESCRIPTIVE",
)

FORBIDDEN_PII_KEYS = {
    "studentname",
    "student_name",
    "studentemail",
    "student_email",
    "studentid",
    "student_id",
    "email",
    "phone",
    "phonenumber",
    "phone_number",
    "userid",
    "user_id",
    "fullname",
    "full_name",
    "firstname",
    "first_name",
    "lastname",
    "last_name",
    "username",
    "studentnames",
    "studentids",
    "emails",
}

DEFAULT_TIMEOUT_MS = 4500


def _split_text_chunks(transcript_text: Optional[str], lesson_title: str) -> List[Dict[str, Any]]:
    if not transcript_text or not transcript_text.strip():
        return []
    paragraphs = [p.strip() for p in re.split(r"\n\s*\n+", transcript_text.strip()) if p.strip()]
    if len(paragraphs) == 1 and len(paragraphs[0]) > 450:
        sentences = [s.strip() for s in re.split(r"(?<=[.!?])\s+", paragraphs[0]) if s.strip()]
        paragraphs = []
        for idx in range(0, len(sentences), 3):
            paragraphs.append(" ".join(sentences[idx : idx + 3]))

    chunks: List[Dict[str, Any]] = []
    for idx, para in enumerate(paragraphs):
        chunks.append({
            "lecture_title": lesson_title,
            "timestamp": f"{idx:02d}:00",
            "start_seconds": idx * 60,
            "text": para,
        })
    return chunks


def _normalize_question_types(question_types: Optional[List[str]]) -> List[str]:
    if not question_types:
        return ["MULTIPLE_CHOICE"]
    normalized: List[str] = []
    for raw in question_types:
        if not raw:
            continue
        candidate = str(raw).strip().upper()
        if candidate in ALLOWED_QUESTION_TYPES and candidate not in normalized:
            normalized.append(candidate)
    return normalized or ["MULTIPLE_CHOICE"]


def _normalize_question_item(item: Dict[str, Any], fallback_type: str, difficulty: str) -> Dict[str, Any]:
    q_type = str(item.get("questionType") or fallback_type).strip().upper()
    if q_type not in ALLOWED_QUESTION_TYPES:
        q_type = fallback_type

    raw_options = item.get("options")
    options: List[str] = []
    if isinstance(raw_options, list):
        options = [str(opt).strip() for opt in raw_options if str(opt).strip()]

    if q_type == "TRUE_FALSE":
        options = ["True", "False"]
        correct_answer = str(item.get("correctAnswer") or "True").strip()
        if correct_answer.lower() not in ("true", "false"):
            correct_answer = "True"
        else:
            correct_answer = "True" if correct_answer.lower() == "true" else "False"
    elif q_type in ("MULTIPLE_CHOICE", "MULTIPLE_SELECT"):
        if len(options) < 2:
            options = [
                "Core concept explained in the lesson",
                "Unrelated edge case outside lesson scope",
                "Incorrect assumption contradicted by the lesson",
                "Partial heuristic without verification",
            ]
        raw_correct = item.get("correctAnswer")
        if isinstance(raw_correct, list):
            correct_answer = ", ".join(str(x).strip() for x in raw_correct if str(x).strip())
        else:
            correct_answer = str(raw_correct or options[0]).strip()
        if q_type == "MULTIPLE_SELECT" and "," not in correct_answer and len(options) >= 2:
            correct_answer = f"{options[0]}, {options[1]}"
    elif q_type == "NUMERICAL":
        options = []
        correct_answer = str(item.get("correctAnswer") if item.get("correctAnswer") is not None else "0").strip()
    else:  # DESCRIPTIVE
        options = []
        correct_answer = str(item.get("correctAnswer") or "").strip()

    numerical_tolerance = None
    if q_type == "NUMERICAL":
        try:
            numerical_tolerance = float(item.get("numericalTolerance", 0.01))
        except (TypeError, ValueError):
            numerical_tolerance = 0.01

    grading_rubric = item.get("gradingRubric")
    if q_type == "DESCRIPTIVE" and not (grading_rubric and str(grading_rubric).strip()):
        grading_rubric = (
            "Full marks: accurately defines the concept, connects it to the lesson example, "
            "and explains key trade-offs or constraints."
        )

    return {
        "questionText": str(item.get("questionText") or "").strip(),
        "questionType": q_type,
        "options": options,
        "correctAnswer": correct_answer,
        "numericalTolerance": numerical_tolerance,
        "gradingRubric": str(grading_rubric).strip() if grading_rubric else None,
        "explanation": str(item.get("explanation") or "Grounded in the selected lecture content.").strip(),
        "difficulty": str(item.get("difficulty") or difficulty).strip().upper(),
        "origin": "AI_GENERATED",
        "reviewStatus": "DRAFT",
    }


def _extract_focus_concepts(chunks: List[Dict[str, Any]], lesson_title: str) -> List[str]:
    concepts: List[str] = []
    for chunk in chunks:
        text = (chunk.get("text") or "").strip()
        if not text:
            continue
        first_sentence = re.split(r"(?<=[.!?])\s+", text)[0].strip()
        if first_sentence:
            concepts.append(first_sentence[:140])
    if not concepts:
        concepts.append(f"the core concepts covered in {lesson_title}")
    return concepts


def _build_offline_draft_questions(
    lesson_title: str,
    count: int,
    question_types: List[str],
    difficulty: str,
    chunks: List[Dict[str, Any]],
) -> List[Dict[str, Any]]:
    concepts = _extract_focus_concepts(chunks, lesson_title)
    drafts: List[Dict[str, Any]] = []

    for idx in range(count):
        q_type = question_types[idx % len(question_types)]
        snippet = concepts[idx % len(concepts)]
        number = idx + 1

        if q_type == "MULTIPLE_CHOICE":
            raw_item = {
                "questionText": f"[{difficulty}] Based on '{lesson_title}', which statement best aligns with: \"{snippet}\"?",
                "questionType": "MULTIPLE_CHOICE",
                "options": [
                    f"It directly applies the core principle described in {lesson_title}.",
                    "It recommends skipping validation and ignoring boundary conditions.",
                    "It contradicts the mechanism emphasized in the lecture notes.",
                    "It applies only when no input data is provided.",
                ],
                "correctAnswer": f"It directly applies the core principle described in {lesson_title}.",
                "explanation": f"Derived from {lesson_title} (draft #{number}): {snippet}",
                "difficulty": difficulty,
            }
        elif q_type == "MULTIPLE_SELECT":
            opt1 = f"Enforces the core invariant introduced in {lesson_title}"
            opt2 = "Accounts for edge cases highlighted in the lecture context"
            raw_item = {
                "questionText": f"[{difficulty}] Select all statements that accurately reflect '{lesson_title}' regarding: \"{snippet}\".",
                "questionType": "MULTIPLE_SELECT",
                "options": [
                    opt1,
                    opt2,
                    "Discards correctness guarantees under load",
                    "Assumes infinite resources without trade-offs",
                ],
                "correctAnswer": f"{opt1}, {opt2}",
                "explanation": f"Both selected statements match the key principles in {lesson_title}.",
                "difficulty": difficulty,
            }
        elif q_type == "TRUE_FALSE":
            raw_item = {
                "questionText": f"[{difficulty}] True or False: In '{lesson_title}', understanding \"{snippet}\" is essential for applying the topic correctly.",
                "questionType": "TRUE_FALSE",
                "options": ["True", "False"],
                "correctAnswer": "True",
                "explanation": f"The lecture '{lesson_title}' explicitly emphasizes this concept.",
                "difficulty": difficulty,
            }
        elif q_type == "NUMERICAL":
            found_numbers = re.findall(r"\b\d+(?:\.\d+)?\b", snippet)
            answer_val = found_numbers[0] if found_numbers else str(number * 2)
            raw_item = {
                "questionText": (
                    f"[{difficulty}] Using the quantitative relationship from '{lesson_title}' "
                    f"(context: \"{snippet}\"), compute the expected numeric value for case #{number}."
                ),
                "questionType": "NUMERICAL",
                "options": [],
                "correctAnswer": answer_val,
                "numericalTolerance": 0.05,
                "explanation": f"Verify the exact calculation against the worked example in {lesson_title}.",
                "difficulty": difficulty,
            }
        else:  # DESCRIPTIVE
            raw_item = {
                "questionText": (
                    f"[{difficulty}] In your own words, explain the significance and practical trade-offs of "
                    f"\"{snippet}\" as covered in '{lesson_title}'."
                ),
                "questionType": "DESCRIPTIVE",
                "options": [],
                "correctAnswer": "",
                "gradingRubric": (
                    f"Award 40% for accurate concept definition from {lesson_title}, "
                    "30% for concrete technical reasoning, and 30% for trade-offs or edge cases."
                ),
                "explanation": "Requires instructor review using the provided grading rubric.",
                "difficulty": difficulty,
            }

        drafts.append(_normalize_question_item(raw_item, q_type, difficulty))

    return drafts


def suggest_quiz_questions(
    transcript_text: Optional[str] = None,
    video_id: Optional[str] = None,
    lesson_title: str = "Course Lesson",
    count: int = 5,
    question_types: Optional[List[str]] = None,
    difficulty: str = "MEDIUM",
    rotator: Optional[GeminiKeyRotator] = None,
) -> Dict[str, Any]:
    """
    Step 67 / FR-I53: Generates N unsaved draft quiz question suggestions grounded in lecture/lesson content.
    Uses GeminiKeyRotator(timeout_ms=4500) for NFR-04 compliance with deterministic offline fallback.
    """
    safe_title = (lesson_title or "Course Lesson").strip() or "Course Lesson"
    safe_count = max(1, min(20, int(count or 5)))
    safe_types = _normalize_question_types(question_types)
    safe_difficulty = (difficulty or "MEDIUM").strip().upper()
    if safe_difficulty not in ("EASY", "MEDIUM", "HARD"):
        safe_difficulty = "MEDIUM"

    chunks: List[Dict[str, Any]] = []
    if transcript_text and transcript_text.strip():
        chunks.extend(_split_text_chunks(transcript_text, safe_title))
    if video_id and str(video_id).strip():
        yt_lines = fetch_youtube_transcript(str(video_id).strip(), safe_title)
        chunks.extend(group_transcript_chunks(yt_lines, window_size=8))

    active_rotator = rotator or GeminiKeyRotator(timeout_ms=DEFAULT_TIMEOUT_MS)
    query = f"{safe_title} {' '.join(safe_types)} {safe_difficulty} key concepts"
    matched_chunks = (
        semantic_search_chunks(query, chunks, top_k=min(6, max(3, safe_count)), rotator=active_rotator)
        if chunks
        else []
    )

    citations = [
        {
            "lectureTitle": c.get("lecture_title", safe_title),
            "timestamp": c.get("timestamp", "00:00"),
            "excerpt": (c.get("text") or "")[:180],
        }
        for c in matched_chunks
    ]
    context_str = "\n".join(
        f"[{c.get('lecture_title', safe_title)} @ {c.get('timestamp', '00:00')}]: {c.get('text', '')}"
        for c in matched_chunks
    )

    if active_rotator.is_configured():
        prompt = f"""You are an expert university instructor assistant.
Generate EXACTLY {safe_count} draft quiz questions for the lesson "{safe_title}".
Difficulty: {safe_difficulty}
Allowed question types (cycle across these): {json.dumps(safe_types)}

Grounded Lesson / Transcript Context:
{context_str or "No transcript provided; generate conceptual questions strictly aligned with the lesson title."}

Return ONLY a valid JSON array of {safe_count} objects with this exact schema:
[
  {{
    "questionText": "...",
    "questionType": "MULTIPLE_CHOICE | MULTIPLE_SELECT | TRUE_FALSE | NUMERICAL | DESCRIPTIVE",
    "options": ["Option A", "Option B", "Option C", "Option D"],
    "correctAnswer": "Exact correct option text (or comma-separated for MULTIPLE_SELECT, True/False for TRUE_FALSE, numeric string for NUMERICAL, empty string for DESCRIPTIVE)",
    "numericalTolerance": 0.01,
    "gradingRubric": "Concise rubric for DESCRIPTIVE questions or null",
    "explanation": "Concise explanation citing lesson context",
    "origin": "AI_GENERATED"
  }}
]
"""
        try:
            raw_response = active_rotator.generate_content(prompt)
            parsed = _extract_json_block(raw_response)
            if isinstance(parsed, dict) and isinstance(parsed.get("questions"), list):
                parsed = parsed["questions"]
            if isinstance(parsed, list) and parsed:
                normalized: List[Dict[str, Any]] = []
                for idx, item in enumerate(parsed[:safe_count]):
                    if isinstance(item, dict) and str(item.get("questionText") or "").strip():
                        fallback_type = safe_types[idx % len(safe_types)]
                        normalized.append(_normalize_question_item(item, fallback_type, safe_difficulty))
                if normalized:
                    if len(normalized) < safe_count:
                        remainder = _build_offline_draft_questions(
                            safe_title,
                            safe_count - len(normalized),
                            safe_types,
                            safe_difficulty,
                            matched_chunks,
                        )
                        normalized.extend(remainder)
                    return {
                        "questions": normalized[:safe_count],
                        "citations": citations,
                        "mode": "GEMINI_RAG",
                        "label": "AI-generated",
                    }
        except Exception:
            pass

    fallback_questions = _build_offline_draft_questions(
        safe_title, safe_count, safe_types, safe_difficulty, matched_chunks
    )
    return {
        "questions": fallback_questions,
        "citations": citations,
        "mode": "DETERMINISTIC_FALLBACK",
        "label": "AI-generated",
    }


def _assert_no_pii(payload: Any, path: str = "") -> None:
    """Recursively verifies that no student PII keys or email strings are sent to the AI layer."""
    if isinstance(payload, dict):
        for key, value in payload.items():
            key_norm = re.sub(r"[^a-z0-9_]", "", str(key).lower())
            if key_norm in FORBIDDEN_PII_KEYS:
                raise ValueError(f"PII field '{path + str(key)}' is strictly prohibited in AI analytics payloads.")
            _assert_no_pii(value, f"{path}{key}.")
    elif isinstance(payload, list):
        for idx, item in enumerate(payload):
            _assert_no_pii(item, f"{path}[{idx}].")
    elif isinstance(payload, str):
        if re.search(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}", payload):
            raise ValueError(f"Potential PII email address detected at '{path}'. Strip all student PII first.")


def _to_str_list(value: Any, fallback: List[str]) -> List[str]:
    if isinstance(value, list):
        cleaned = [str(v).strip() for v in value if str(v).strip()]
        if cleaned:
            return cleaned
    if isinstance(value, str) and value.strip():
        return [value.strip()]
    return fallback


def summarize_performance_trends(
    course_title: str,
    aggregated_metrics: Dict[str, Any],
    rotator: Optional[GeminiKeyRotator] = None,
) -> Dict[str, Any]:
    """
    Step 69 / FR-I54: Summarizes anonymized cohort performance trends into Strengths, Weak Topics,
    At-Risk Cohort Indicators, and Recommended Actions. Strictly rejects student PII.
    """
    if not isinstance(aggregated_metrics, dict):
        raise ValueError("aggregated_metrics must be a JSON object of anonymized cohort metrics.")

    _assert_no_pii(aggregated_metrics)
    safe_course = (course_title or "Course").strip() or "Course"

    accuracy = float(aggregated_metrics.get("overallCohortAccuracyPercentage", 0.0) or 0.0)
    wrong_rate = float(aggregated_metrics.get("overallCohortWrongRatePercentage", 0.0) or 0.0)
    total_enrolled = int(aggregated_metrics.get("totalEnrolledStudents", 0) or 0)
    pass_rate = float(aggregated_metrics.get("cohortPassRatePercentage", 0.0) or 0.0)
    avg_completion = float(aggregated_metrics.get("averageCourseCompletionPercentage", 0.0) or 0.0)
    at_risk_count = int(aggregated_metrics.get("atRiskStudentCount", 0) or 0)
    priority_topics = [str(t) for t in (aggregated_metrics.get("priorityReviewTopics") or []) if str(t).strip()]
    weakest_topics_raw = aggregated_metrics.get("weakestTopics") or []
    ambiguous_count = int(aggregated_metrics.get("flaggedAmbiguousQuestionCount", 0) or 0)

    active_rotator = rotator or GeminiKeyRotator(timeout_ms=DEFAULT_TIMEOUT_MS)
    if active_rotator.is_configured():
        prompt = f"""You are an instructional analytics copilot for "{safe_course}".
Analyze ONLY the anonymized cohort metrics below (no student PII exists) and produce a concise instructor briefing.

Anonymized Metrics:
{json.dumps(aggregated_metrics, default=str)}

Return ONLY valid JSON matching this exact structure:
{{
  "strengths": ["1-3 concise bullet points highlighting cohort strengths"],
  "weakTopics": ["1-4 concise bullet points on weakest topics and missed questions"],
  "atRiskSummary": "Concise paragraph describing at-risk cohort indicators and completion/pass trends",
  "recommendedActions": ["2-4 concrete instructional actions"],
  "label": "AI-generated"
}}
"""
        try:
            raw_response = active_rotator.generate_content(prompt)
            parsed = _extract_json_block(raw_response)
            if isinstance(parsed, dict) and (parsed.get("strengths") or parsed.get("atRiskSummary")):
                return {
                    "strengths": _to_str_list(parsed.get("strengths"), [f"Cohort accuracy is {accuracy:.1f}% across evaluated responses."]),
                    "weakTopics": _to_str_list(parsed.get("weakTopics"), priority_topics or ["No critical weak topics identified yet."]),
                    "atRiskSummary": str(parsed.get("atRiskSummary") or "").strip(),
                    "recommendedActions": _to_str_list(parsed.get("recommendedActions"), ["Review priority missed topics in the next live session."]),
                    "label": "AI-generated",
                    "mode": "GEMINI_ANALYTICS",
                }
        except Exception:
            pass

    # Deterministic offline fallback
    strengths: List[str] = []
    if accuracy >= 70.0:
        strengths.append(f"Strong overall cohort accuracy at {accuracy:.1f}% across evaluated assessment items.")
    elif accuracy > 0.0:
        strengths.append(f"Baseline cohort accuracy is {accuracy:.1f}% across submitted assessments.")
    if pass_rate >= 65.0:
        strengths.append(f"Healthy quiz pass rate of {pass_rate:.1f}% among active test-takers.")
    if avg_completion >= 60.0:
        strengths.append(f"Steady lecture engagement with {avg_completion:.1f}% average course completion.")
    if not strengths:
        strengths.append(f"Cohort tracking is active for '{safe_course}' ({total_enrolled} enrolled learners).")

    weak_topics: List[str] = []
    for item in weakest_topics_raw[:5]:
        if isinstance(item, dict) and item.get("topic"):
            w_rate = float(item.get("wrongRatePercentage", 0.0) or 0.0)
            weak_topics.append(f"{item['topic']} ({w_rate:.1f}% wrong rate)")
        elif isinstance(item, str) and item.strip():
            weak_topics.append(item.strip())
    if not weak_topics and priority_topics:
        weak_topics = [f"{topic} flagged for priority review" for topic in priority_topics[:5]]
    if not weak_topics:
        weak_topics = [f"Overall wrong rate is {wrong_rate:.1f}%; collect additional graded responses to isolate topic gaps."]

    if at_risk_count > 0:
        at_risk_pct = (at_risk_count * 100.0 / total_enrolled) if total_enrolled > 0 else 0.0
        at_risk_summary = (
            f"{at_risk_count} of {total_enrolled} enrolled students ({at_risk_pct:.1f}%) show at-risk indicators "
            f"(low completion < 40% or failing quiz attempts). Average course completion is {avg_completion:.1f}% "
            f"with a {pass_rate:.1f}% cohort pass rate."
        )
    else:
        at_risk_summary = (
            f"No immediate at-risk cohort spike detected across {total_enrolled} enrolled students "
            f"(average completion {avg_completion:.1f}%, pass rate {pass_rate:.1f}%)."
        )

    recommended_actions: List[str] = []
    if priority_topics:
        recommended_actions.append(f"Host a targeted recap or add worked examples for: {', '.join(priority_topics[:3])}.")
    if ambiguous_count > 0:
        recommended_actions.append(
            f"Audit {ambiguous_count} low-accuracy / potentially ambiguous question(s) in the Question Bank for clarity."
        )
    if at_risk_count > 0:
        recommended_actions.append(
            f"Send an anonymized cohort reminder and optional practice quiz to re-engage the {at_risk_count} at-risk learners."
        )
    if not recommended_actions:
        recommended_actions.append("Continue monitoring quiz accuracy and publish formative practice checks before major exams.")

    return {
        "strengths": strengths,
        "weakTopics": weak_topics,
        "atRiskSummary": at_risk_summary,
        "recommendedActions": recommended_actions,
        "label": "AI-generated",
        "mode": "DETERMINISTIC_FALLBACK",
    }
